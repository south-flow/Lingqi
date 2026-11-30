"""实时路由：追踪会话创建与 WebSocket 混合定位 + GPU SAM 2.1 分割传播。"""

import uuid
from typing import List, Optional, Tuple

import numpy as np
from fastapi import APIRouter, WebSocket, WebSocketDisconnect
from starlette.concurrency import run_in_threadpool

from ..schemas import ApiSuccessResponse, StartTrackingRequest, TrackingSession
from ..services.api_response import success_response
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
    session_id = str(uuid.uuid4())
    steps: List[str] = []
    if isinstance(request.task_repr, dict):
        raw_steps = request.task_repr.get("steps")
        if isinstance(raw_steps, list):
            steps = [str(s) for s in raw_steps if str(s).strip()]
    prompt = _build_grounding_prompt(request.device_name, request.control, request.spatial_description)
    with runtime.session_lock:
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
            "fps": "8-15 FPS",
            "pipeline": request.pipeline,
            "sam2_ready": bool(status.get("sam2_ckpt_exists")),
            "device": status.get("device", "cpu"),
        }
    )


@router.websocket("/ws/tracking/{session_id}")
async def ws_tracking(websocket: WebSocket, session_id: str):
    await websocket.accept()
    with runtime.session_lock:
        session = runtime.sessions.get(session_id)
    if session is None:
        await websocket.send_json({"type": "status", "message": "invalid session"})
        await websocket.close()
        return
    await websocket.send_json({"type": "status", "message": "tracking session ready"})
    try:
        while True:
            payload = await websocket.receive_json()
            msg_type = payload.get("type")

            if msg_type == "relocalize":
                session.last_point = None
                session.last_gray = None
                norm_x = payload.get("hint_norm_x")
                norm_y = payload.get("hint_norm_y")
                if isinstance(norm_x, (int, float)) and isinstance(norm_y, (int, float)):
                    session.relocalize_norm_hint = (
                        max(0.0, min(1.0, float(norm_x))),
                        max(0.0, min(1.0, float(norm_y))),
                    )
                    session.relocalize_hint = None
                else:
                    hint_x = payload.get("hint_center_x")
                    hint_y = payload.get("hint_center_y")
                    if isinstance(hint_x, (int, float)) and isinstance(hint_y, (int, float)):
                        session.relocalize_hint = (float(hint_x), float(hint_y))
                    session.relocalize_norm_hint = None
                await websocket.send_json({"type": "status", "message": "已触发重新定位"})
                continue

            if msg_type == "switch_control":
                new_control = str(payload.get("control") or "").strip()
                new_spatial = str(payload.get("spatial_description") or "").strip()
                raw_steps = payload.get("steps")
                if new_control:
                    session.control = new_control
                session.spatial_description = new_spatial
                if isinstance(raw_steps, list):
                    session.steps = [str(s) for s in raw_steps if str(s).strip()]
                session.prompt = _build_grounding_prompt(
                    session.device_name,
                    session.control,
                    session.spatial_description,
                )
                session.last_point = None
                session.last_gray = None
                session.init_points = None
                session.relocalize_hint = None
                session.relocalize_norm_hint = None
                session.frame_idx = 0
                session.first_area_ratio = 0.0
                await websocket.send_json(
                    {"type": "status", "message": f"切换追踪控件：{session.control}"}
                )
                continue

            if msg_type == "init_points":
                points = payload.get("points", [])
                parsed: List[Tuple[float, float]] = []
                if isinstance(points, list):
                    for p in points:
                        if not isinstance(p, dict):
                            continue
                        x, y = p.get("x"), p.get("y")
                        if isinstance(x, (int, float)) and isinstance(y, (int, float)):
                            parsed.append((float(x), float(y)))
                if parsed:
                    session.init_points = parsed
                    await websocket.send_json(
                        {"type": "status", "message": f"received {len(parsed)} init_points"}
                    )
                continue

            if msg_type != "frame":
                continue

            image_b64 = payload.get("image_b64")
            if not image_b64:
                continue

            frame_id = int(payload.get("frame_id", 0))
            image = storage_service.decode_b64_to_pil(image_b64)
            w, h = image.size
            curr_gray = np.asarray(image.convert("L"), dtype=np.float32)

            point: Optional[Tuple[float, float]] = None
            extra_points: Optional[List[Tuple[float, float]]] = None
            relocalized = False

            if session.relocalize_norm_hint is not None:
                nx, ny = session.relocalize_norm_hint
                point = (nx * max(1, w), ny * max(1, h))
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
                    image,
                    session.prompt,
                    control=session.control,
                    spatial_description=session.spatial_description,
                )
                point = (px, py)
                session.grounding_source = src
                relocalized = True

            try:
                mask, conf = await run_in_threadpool(
                    model_runtime.sam2_segment_with_point, image, point, extra_points=extra_points
                )
            except Exception as e:
                await websocket.send_json(
                    {
                        "type": "tracking_result",
                        "frame_id": frame_id,
                        "confidence": 0.0,
                        "center_x": float(point[0]),
                        "center_y": float(point[1]),
                        "center_norm_x": float(point[0]) / float(max(1, w)),
                        "center_norm_y": float(point[1]) / float(max(1, h)),
                        "area_ratio": 0.0,
                        "drift_pixels": 999.0,
                        "relocalized": relocalized,
                        "bbox_norm": [],
                        "polygon_norm": [],
                        "image_width": w,
                        "image_height": h,
                        "control": session.control,
                        "grounding_source": session.grounding_source,
                        "error": str(e)[:160],
                    }
                )
                continue

            geom = model_runtime.extract_mask_geometry(mask, point)
            cx = float(geom["center_x"])
            cy = float(geom["center_y"])
            area_ratio = float(geom["area_ratio"])
            drift = 0.0 if session.last_point is None else float(np.hypot(cx - session.last_point[0], cy - session.last_point[1]))

            if session.grounding_source != "user_tap" and (area_ratio < 0.0005 or area_ratio > 0.85 or drift > 55.0):
                px, py, src = model_runtime.ground_control_point(
                    image,
                    session.prompt,
                    control=session.control,
                    spatial_description=session.spatial_description,
                )
                if np.hypot(px - point[0], py - point[1]) > 4.0 or area_ratio == 0.0:
                    try:
                        mask, conf = await run_in_threadpool(model_runtime.sam2_segment_with_point, image, (px, py))
                        geom = model_runtime.extract_mask_geometry(mask, (px, py))
                        cx = float(geom["center_x"])
                        cy = float(geom["center_y"])
                        area_ratio = float(geom["area_ratio"])
                        session.grounding_source = src
                        relocalized = True
                    except Exception:
                        pass

            session.last_point = (cx, cy)
            session.last_gray = curr_gray
            session.last_area_ratio = area_ratio
            if session.frame_idx == 0 and area_ratio > 0.0:
                session.first_area_ratio = area_ratio
            session.frame_idx += 1

            await websocket.send_json(
                {
                    "type": "tracking_result",
                    "frame_id": frame_id,
                    "confidence": conf,
                    "center_x": cx,
                    "center_y": cy,
                    "center_norm_x": float(geom["center_norm_x"]),
                    "center_norm_y": float(geom["center_norm_y"]),
                    "area_ratio": area_ratio,
                    "drift_pixels": drift,
                    "relocalized": relocalized,
                    "bbox_norm": geom["bbox_norm"],
                    "polygon_norm": geom["polygon_norm"],
                    "image_width": w,
                    "image_height": h,
                    "control": session.control,
                    "grounding_source": session.grounding_source,
                }
            )
    except WebSocketDisconnect:
        pass
    finally:
        with runtime.session_lock:
            runtime.sessions.pop(session_id, None)
