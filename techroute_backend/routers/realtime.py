"""实时路由：追踪会话创建与 WebSocket 混合定位 + GPU SAM 2.1 分割传播。"""

import json
import math
import time
import uuid
from typing import List, Optional, Tuple

import numpy as np
from fastapi import APIRouter, WebSocket, WebSocketDisconnect
from starlette.concurrency import run_in_threadpool

from ..schemas import ApiSuccessResponse, StartTrackingRequest, TrackingSession
from ..services.api_response import error_response, success_response
from ..services import model_runtime
from ..services import state as runtime
from ..services import storage as storage_service

router = APIRouter(tags=["realtime"])


def _build_grounding_prompt(device_name: str, control: str, spatial_description: str) -> str:
    return (
        f"Point to the control '{control}' on device '{device_name}'. "
        f"Spatial hint: {spatial_description or 'panel'}"
    )


@router.post("/v1/tracking/sam2/start", response_model=ApiSuccessResponse)
def start_tracking(request: StartTrackingRequest):
    if not request.device_name.strip() or not request.control.strip():
        return error_response(400, "invalid_tracking_target", "设备名称和目标控件不能为空。")
    session_id = str(uuid.uuid4())
    steps: List[str] = []
    if isinstance(request.task_repr, dict):
        raw_steps = request.task_repr.get("steps")
        if isinstance(raw_steps, list):
            steps = [str(s) for s in raw_steps if str(s).strip()]
    prompt = _build_grounding_prompt(request.device_name, request.control, request.spatial_description)
    with runtime.session_lock:
        runtime.prune_pending_sessions()
        if len(runtime.sessions) >= 128:
            return error_response(503, "tracking_capacity_reached", "追踪会话已满，请稍后重试。")
        runtime.session_created_at[session_id] = time.monotonic()
        runtime.sessions[session_id] = TrackingSession(
            session_id=session_id,
            prompt=prompt,
            device_name=request.device_name,
            control=request.control,
            anchor_ref=request.anchor_ref,
            spatial_description=request.spatial_description,
            steps=steps,
            video_mode=False,
        )
    status = model_runtime.get_runtime_status()
    return success_response(
        {
            "session_id": session_id,
            "confidence": 0.0,
            "fps": "待测量",
            "tracking_mode": "single_image_sam2_with_patch_tracking",
            "pipeline": request.pipeline,
            "sam2_ready": bool(status.get("sam2_loaded")),
            "sam2_weights_available": bool(status.get("sam2_ckpt_exists")),
            "device": status.get("device", "cpu"),
        }
    )


def _finite_number(value) -> bool:
    return isinstance(value, (int, float)) and not isinstance(value, bool) and math.isfinite(value)


def _reset_tracking(session: TrackingSession) -> None:
    session.last_point = None
    session.last_gray = None
    session.init_points = None
    session.relocalize_hint = None
    session.relocalize_norm_hint = None
    session.frame_idx = 0
    session.first_area_ratio = 0.0
    session.last_area_ratio = 0.0


def _frame_error(payload: dict, message: str, session: TrackingSession) -> dict:
    frame_id = payload.get("frame_id", 0)
    if not isinstance(frame_id, int) or isinstance(frame_id, bool):
        frame_id = 0
    return {
        "type": "tracking_result", "frame_id": frame_id, "confidence": 0.0,
        "center_x": 0.0, "center_y": 0.0, "center_norm_x": 0.0, "center_norm_y": 0.0,
        "area_ratio": 0.0, "drift_pixels": 0.0, "relocalized": False,
        "bbox_norm": [], "polygon_norm": [], "image_width": 0, "image_height": 0,
        "control": session.control, "grounding_source": session.grounding_source,
        "tracking_mode": "single_image_sam2_with_patch_tracking",
        "error": message, "error_code": "frame_processing_failed",
    }


def _process_frame(session: TrackingSession, payload: dict) -> dict:
    """One stream owns the session; all blocking vision work runs off the event loop."""
    started = time.perf_counter()
    frame_id = payload.get("frame_id", 0)
    if not isinstance(frame_id, int) or isinstance(frame_id, bool) or frame_id < 0:
        raise ValueError("frame_id 必须是非负整数。")
    image_b64 = payload.get("image_b64")
    if not isinstance(image_b64, str) or not image_b64 or len(image_b64) > 12_000_000:
        raise ValueError("需要有效且不超过限制的图片。")
    image = storage_service.decode_b64_to_pil(image_b64)
    w, h = image.size
    curr_gray = np.asarray(image.convert("L"), dtype=np.float32)
    if float(curr_gray.max()) < 8.0:
        raise ValueError("相机画面全黑或过暗，请等待预览就绪并对准明亮的设备。")
    extra_points = None
    relocalized = False

    # Pixel coordinates from another resolution are invalid; re-ground instead.
    if session.last_gray is not None and session.last_gray.shape != curr_gray.shape:
        session.last_point = None
        session.last_gray = None

    if session.relocalize_norm_hint is not None:
        nx, ny = session.relocalize_norm_hint
        point = (nx * max(0, w - 1), ny * max(0, h - 1))
        session.relocalize_norm_hint = None
        session.grounding_source = "user_tap"
        relocalized = True
    elif session.relocalize_hint is not None:
        point = session.relocalize_hint
        session.relocalize_hint = None
        session.grounding_source = "hint"
        relocalized = True
    elif session.init_points:
        extra_points = list(session.init_points)
        point = extra_points[len(extra_points) // 2]
        session.init_points = None
        session.grounding_source = "init_points"
        relocalized = True
    elif session.last_point is not None:
        point = model_runtime.track_point_patch(session.last_gray, curr_gray, session.last_point)
    else:
        px, py, src = model_runtime.ground_control_point(
            image, session.prompt, control=session.control, spatial_description=session.spatial_description,
        )
        point = (px, py)
        session.grounding_source = src
        relocalized = True
    if not all(_finite_number(v) for v in point):
        raise ValueError("定位结果包含无效坐标。")
    point = (max(0.0, min(float(w - 1), point[0])), max(0.0, min(float(h - 1), point[1])))
    mask, conf = model_runtime.sam2_segment_with_point(image, point, extra_points=extra_points)
    geom = model_runtime.extract_mask_geometry(mask, point)
    cx, cy = float(geom["center_x"]), float(geom["center_y"])
    area_ratio = float(geom["area_ratio"])
    previous_point = session.last_point
    drift = 0.0 if previous_point is None else float(np.hypot(cx - previous_point[0], cy - previous_point[1]))

    if session.grounding_source != "user_tap" and (area_ratio < 0.0005 or area_ratio > 0.85 or drift > 55.0):
        # A failed optional refinement must not destroy a successful current mask.
        try:
            px, py, src = model_runtime.ground_control_point(
                image, session.prompt, control=session.control, spatial_description=session.spatial_description,
            )
            if np.hypot(px - point[0], py - point[1]) > 4.0 or area_ratio == 0.0:
                candidate_mask, candidate_conf = model_runtime.sam2_segment_with_point(image, (px, py))
                candidate_geom = model_runtime.extract_mask_geometry(candidate_mask, (px, py))
                if candidate_geom["area_ratio"] > 0:
                    geom, conf = candidate_geom, candidate_conf
                    cx, cy = float(geom["center_x"]), float(geom["center_y"])
                    area_ratio = float(geom["area_ratio"])
                    session.grounding_source = src
                    relocalized = True
        except Exception:
            pass

    drift = 0.0 if previous_point is None else float(np.hypot(cx - previous_point[0], cy - previous_point[1]))
    if not _finite_number(conf):
        raise ValueError("分割模型返回无效置信度。")
    if area_ratio <= 0:
        conf = 0.0
        session.last_point = None
        session.last_gray = None
    else:
        session.last_point = (cx, cy)
        session.last_gray = curr_gray
    session.last_area_ratio = area_ratio
    if (session.frame_idx == 0 or relocalized) and area_ratio > 0:
        session.first_area_ratio = area_ratio
    session.frame_idx += 1
    elapsed_ms = (time.perf_counter() - started) * 1000.0
    result = {
        "type": "tracking_result", "frame_id": frame_id,
        "confidence": float(max(0.0, min(1.0, conf))),
        "center_x": cx, "center_y": cy,
        "center_norm_x": float(geom["center_norm_x"]), "center_norm_y": float(geom["center_norm_y"]),
        "area_ratio": area_ratio, "drift_pixels": drift, "relocalized": relocalized,
        "bbox_norm": geom["bbox_norm"], "polygon_norm": geom["polygon_norm"],
        "image_width": w, "image_height": h, "control": session.control,
        "grounding_source": session.grounding_source,
        "processing_ms": round(elapsed_ms, 2),
        "tracking_mode": "single_image_sam2_with_patch_tracking",
    }
    if area_ratio <= 0:
        result["error_code"] = "empty_mask"
        result["error"] = "当前帧未分割到目标，请重新定位或调整拍摄角度。"
    return result


@router.websocket("/ws/tracking/{session_id}")
async def ws_tracking(websocket: WebSocket, session_id: str):
    await websocket.accept()
    with runtime.session_lock:
        runtime.prune_pending_sessions()
        session = runtime.sessions.get(session_id)
        busy = session_id in runtime.active_sessions
        if session is not None and not busy:
            runtime.active_sessions.add(session_id)
    if session is None or busy:
        await websocket.send_json({"type": "status", "message": "session already connected" if busy else "invalid session"})
        await websocket.close(code=1008)
        return
    try:
        await websocket.send_json({"type": "status", "message": "tracking session ready"})
        while True:
            try:
                payload = await websocket.receive_json()
            except (json.JSONDecodeError, UnicodeDecodeError):
                await websocket.send_json({"type": "status", "message": "消息必须是有效 JSON。"})
                continue
            if not isinstance(payload, dict):
                await websocket.send_json({"type": "status", "message": "消息必须是 JSON 对象。"})
                continue
            msg_type = payload.get("type")
            if msg_type == "relocalize":
                _reset_tracking(session)
                nx, ny = payload.get("hint_norm_x"), payload.get("hint_norm_y")
                x, y = payload.get("hint_center_x"), payload.get("hint_center_y")
                if _finite_number(nx) and _finite_number(ny):
                    session.relocalize_norm_hint = (max(0.0, min(1.0, nx)), max(0.0, min(1.0, ny)))
                elif _finite_number(x) and _finite_number(y):
                    session.relocalize_hint = (float(x), float(y))
                await websocket.send_json({"type": "status", "message": "已触发重新定位"})
            elif msg_type == "switch_control":
                new_control = str(payload.get("control") or "").strip()
                if not new_control:
                    await websocket.send_json({"type": "status", "message": "目标控件不能为空。"})
                    continue
                session.control = new_control
                session.spatial_description = str(payload.get("spatial_description") or "").strip()
                raw_steps = payload.get("steps")
                session.steps = [str(s) for s in raw_steps if str(s).strip()] if isinstance(raw_steps, list) else []
                session.prompt = _build_grounding_prompt(session.device_name, session.control, session.spatial_description)
                _reset_tracking(session)
                await websocket.send_json({"type": "status", "message": f"切换追踪控件：{session.control}"})
            elif msg_type == "init_points":
                points = payload.get("points", [])
                parsed = [(float(p["x"]), float(p["y"])) for p in points[:9]
                          if isinstance(p, dict) and _finite_number(p.get("x")) and _finite_number(p.get("y"))] if isinstance(points, list) else []
                if parsed:
                    _reset_tracking(session)
                    session.init_points = parsed
                await websocket.send_json({"type": "status", "message": f"received {len(parsed)} init_points"})
            elif msg_type == "frame":
                try:
                    result = await run_in_threadpool(_process_frame, session, payload)
                except Exception:
                    # Do not leak model paths or upstream credential-bearing errors.
                    session.last_point = None
                    session.last_gray = None
                    result = _frame_error(payload, "当前帧处理失败，请检查图像及模型配置后重试。", session)
                await websocket.send_json(result)
    except WebSocketDisconnect:
        pass
    finally:
        with runtime.session_lock:
            runtime.sessions.pop(session_id, None)
            runtime.active_sessions.discard(session_id)
            runtime.session_created_at.pop(session_id, None)
