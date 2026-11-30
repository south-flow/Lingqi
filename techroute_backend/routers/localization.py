"""定位路由：点定位、锚点构建、区域问答。"""

import math
import re
from pathlib import Path
from typing import Dict, List, Optional, Tuple

import numpy as np
from fastapi import APIRouter
from PIL import Image

from ..schemas import (
    ApiErrorResponse,
    ApiSuccessResponse,
    BuildAnchorsRequest,
    Molmo2PointRequest,
    MultiViewObservation,
    RegionQaRequest,
)
from ..services.api_response import error_response, success_response
from ..services import llm as llm_service
from ..services import model_runtime
from ..services import state as runtime
from ..services import storage as storage_service

router = APIRouter(tags=["localization"])
@router.post("/v2/localization/molmo2/point", response_model=ApiSuccessResponse, responses={503: {"model": ApiErrorResponse}})
def v2_localization_molmo2_point(request: Molmo2PointRequest):
    img = storage_service.decode_b64_to_pil(request.image_b64)
    try:
        px, py, grounding_source = model_runtime.ground_control_point(img, request.prompt)
    except Exception as e:
        return success_response({"status": "none", "view_id": request.view_id, "reason_code": "grounding_unavailable", "detail": str(e)[:200]})
    w, h = img.size
    px = max(0.0, min(float(max(0, w - 1)), float(px)))
    py = max(0.0, min(float(max(0, h - 1)), float(py)))
    nx = px / max(1.0, float(w))
    ny = py / max(1.0, float(h))
    conf = calibrate_point_confidence(img, (px, py))
    return success_response({"status": "ok", "view_id": request.view_id, "coord_space": "pixel", "x": px, "y": py, "norm_x": nx, "norm_y": ny, "image_width": w, "image_height": h, "confidence": conf, "model": request.model or grounding_source, "grounding_source": grounding_source})


@router.post("/v2/localization/anchors/build", response_model=ApiSuccessResponse, responses={400: {"model": ApiErrorResponse}, 503: {"model": ApiErrorResponse}})
def v2_build_anchors(request: BuildAnchorsRequest):
    anchor_path = storage_service.record_path(storage_service.ANCHOR_DIR, request.device_id, ".json")
    if anchor_path is None:
        return error_response(400, "invalid_device_id", "The device identifier must be a single name.")
    merged_obs: Dict[str, List[MultiViewObservation]] = {k: list(v) for k, v in request.observations.items()}
    if request.auto_observe:
        # 自动观测作为“补点”而非覆盖，显式观测优先保留。
        try:
            auto_obs = auto_generate_observations(request)
        except Exception as e:
            return error_response(503, "auto_observe_unavailable", "Auto observation failed.", str(e)[:200])
        for key, vals in auto_obs.items():
            merged_obs.setdefault(key, []).extend(vals)

    anchors = []
    for c in request.controls:
        name = str(c.get("control", "")).strip()
        anchor_ref = str(c.get("anchor_ref", "")).strip() or f"anchor_{name[:20] or len(anchors)}"
        obs = merged_obs.get(anchor_ref, [])
        obs = [o for o in obs if o.confidence >= request.confidence_threshold]
        if len(obs) < request.min_views:
            continue
        tri = triangulate_dlt(obs)
        if tri is None:
            continue
        x, y, z, err = tri
        if err > request.reproj_threshold_px:
            continue
        anchors.append({"anchor_ref": anchor_ref, "control": name, "position_3d": {"x": x, "y": y, "z": z}, "reprojection_error_px": err, "support_views": len(obs)})
    payload = {"device_id": request.device_id, "anchors": anchors, "created_at": runtime.now_ms(), "auto_observe": request.auto_observe}
    storage_service.save_json(anchor_path, payload)
    return success_response({"device_id": request.device_id, "anchor_count": len(anchors), "anchors": anchors, "observation_keys": list(merged_obs.keys())})


@router.get("/v2/localization/anchors/{device_id}", response_model=ApiSuccessResponse, responses={404: {"model": ApiErrorResponse}})
def v2_get_anchors(device_id: str):
    path = storage_service.record_path(storage_service.ANCHOR_DIR, device_id, ".json")
    payload = storage_service.load_json(path) if path else None
    if payload is None:
        return error_response(404, "anchors_not_found", "Anchors not found.", f"device_id={device_id}")
    return success_response({"device_id": device_id, "found": True, **payload})


@router.post("/v2/qa/region", response_model=ApiSuccessResponse, responses={404: {"model": ApiErrorResponse}})
def v2_qa_region(request: RegionQaRequest):
    idx_file = storage_service.record_path(storage_service.QA_DIR, request.manual_id, ".json")
    index = storage_service.load_json(idx_file) if idx_file else None
    if index is None:
        return error_response(404, "manual_index_not_found", "Manual QA index not found.", f"manual_id={request.manual_id}")
    img = storage_service.decode_b64_to_pil(request.image_b64)
    roi = crop_with_bbox(img, request.bbox)
    roi_b64 = storage_service.encode_pil_to_b64(roi)
    chunks = index.get("chunks", [])
    from .manual import _build_local_rag_answer, search_chunks as search_zh_chunks

    selected = search_zh_chunks(chunks, request.question, top_k=max(1, request.top_k))
    context_text = "\n".join(f"- control={c.get('control','')} page={c.get('page_no',0)} text={c.get('text','')[:320]}" for c in selected)
    prompt = {
        "model": request.model or llm_service.vlm_model,
        "temperature": 0.2,
        "messages": [
            {"role": "system", "content": "你是说明书问答助手。必须优先依据检索内容回答；信息不足时明确指出缺失项。"},
            {"role": "user", "content": [{"type": "text", "text": f"用户问题：{request.question}\n检索上下文：\n{context_text}"}, {"type": "image_url", "image_url": {"url": f"data:image/png;base64,{roi_b64}"}}]},
        ],
    }
    reply = llm_service.call_llm_raw(prompt) if llm_service.is_configured() else None
    answer = llm_service.extract_text_from_response(reply)
    if not answer:
        answer = _build_local_rag_answer(request.question, selected)
    citations = [{"chunk_id": c.get("id"), "control": c.get("control"), "page_no": c.get("page_no")} for c in selected]
    matched_control = selected[0].get("control", "") if selected else ""
    return success_response({"answer": answer.strip(), "citations": citations, "matched_control": matched_control})


def calibrate_point_confidence(image: Image.Image, point: Tuple[float, float]) -> float:
    w, h = image.size
    x, y = point
    edge_margin = min(x, w - x, y, h - y) / max(1.0, min(w, h) * 0.5)
    edge_score = max(0.0, min(1.0, edge_margin))
    np_img = np.array(image.convert("L"))
    xi, yi = int(round(x)), int(round(y))
    r = 12
    x1, y1 = max(0, xi - r), max(0, yi - r)
    x2, y2 = min(w, xi + r + 1), min(h, yi + r + 1)
    patch = np_img[y1:y2, x1:x2]
    texture_score = 0.0 if patch.size == 0 else max(0.0, min(1.0, float(np.std(patch)) / 64.0))
    conf = 0.55 + 0.25 * edge_score + 0.15 * texture_score
    return max(0.55, min(0.95, conf))


def triangulate_dlt(observations: List[MultiViewObservation]) -> Optional[Tuple[float, float, float, float]]:
    if len(observations) < 2:
        return None
    A = []
    for obs in observations:
        P = np.array(obs.projection_matrix, dtype=np.float64)
        if P.shape != (3, 4):
            continue
        x, y = obs.x, obs.y
        A.append(x * P[2, :] - P[0, :])
        A.append(y * P[2, :] - P[1, :])
    if len(A) < 4:
        return None
    A = np.array(A, dtype=np.float64)
    _, _, Vt = np.linalg.svd(A)
    # 齐次坐标最后一维过小表示退化解，直接丢弃。
    X = Vt[-1]
    if abs(X[3]) < 1e-8:
        return None
    X = X / X[3]
    pt = X[:3]
    err = 0.0
    for obs in observations:
        P = np.array(obs.projection_matrix, dtype=np.float64)
        p = P @ np.array([pt[0], pt[1], pt[2], 1.0], dtype=np.float64)
        if abs(p[2]) < 1e-8:
            continue
        ux, uy = p[0] / p[2], p[1] / p[2]
        err += math.hypot(ux - obs.x, uy - obs.y)
    err = err / max(1, len(observations))
    return float(pt[0]), float(pt[1]), float(pt[2]), float(err)


def crop_with_bbox(image: Image.Image, bbox: List[float]) -> Image.Image:
    if len(bbox) != 4:
        return image
    w, h = image.size
    x1, y1, x2, y2 = bbox
    x1 = max(0, min(w - 1, int(x1)))
    y1 = max(0, min(h - 1, int(y1)))
    x2 = max(x1 + 1, min(w, int(x2)))
    y2 = max(y1 + 1, min(h, int(y2)))
    dx = int((x2 - x1) * 0.12)
    dy = int((y2 - y1) * 0.12)
    x1 = max(0, x1 - dx)
    y1 = max(0, y1 - dy)
    x2 = min(w, x2 + dx)
    y2 = min(h, y2 + dy)
    return image.crop((x1, y1, x2, y2))


def tokenize(text: str) -> List[str]:
    import re

    return [t for t in re.split(r"\W+", text.lower()) if t]


def search_chunks(chunks: List[dict], query: str, top_k: int = 5) -> List[dict]:
    q = set(tokenize(query))
    scored = []
    for ch in chunks:
        t = set(tokenize(ch.get("text", "")))
        overlap = len(q & t)
        scored.append((overlap, ch))
    scored.sort(key=lambda x: x[0], reverse=True)
    return [x[1] for x in scored[:top_k] if x[0] > 0] or [x[1] for x in scored[: min(top_k, len(scored))]]


def auto_generate_observations(request: BuildAnchorsRequest) -> Dict[str, List[MultiViewObservation]]:
    # 基于输入帧和相机投影矩阵，自动为每个控件生成观测点。
    if not request.frame_paths:
        return {}
    pose_map = load_projection_map(request.poses_url, request.frame_paths)
    if not pose_map:
        return {}
    result: Dict[str, List[MultiViewObservation]] = {}
    max_frames = min(12, len(request.frame_paths))
    for control_idx, c in enumerate(request.controls):
        control = str(c.get("control", "")).strip()
        if not control:
            continue
        anchor_ref = str(c.get("anchor_ref", "")).strip() or f"anchor_{control_idx + 1}"
        module = str(c.get("module", "")).strip()
        spatial = str(c.get("spatial_description", "")).strip() or str(c.get("description", "")).strip()
        prompt = f"Point to control '{control}' of module '{module}'. Spatial hint: {spatial}"
        obs_list: List[MultiViewObservation] = []
        for i, fp in enumerate(request.frame_paths[:max_frames]):
            frame_path = storage_service.path_within(storage_service.RECON_DIR, Path(fp))
            if frame_path is None:
                continue
            if not frame_path.exists():
                continue
            projection = pose_map.get(i) or pose_map.get(view_key_from_path(frame_path)) or pose_map.get(f"view_{i}")
            if projection is None:
                # 缺少该帧投影矩阵时跳过，避免生成不可三角化的观测。
                continue
            try:
                image = Image.open(frame_path).convert("RGB")
                point = model_runtime.molmo_ground_point(image, prompt)
            except Exception:
                continue
            if point is None:
                continue
            w, h = image.size
            px = max(0.0, min(float(w - 1), float(point[0])))
            py = max(0.0, min(float(h - 1), float(point[1])))
            obs_list.append(
                MultiViewObservation(
                    view_id=f"view_{i}",
                    x=px,
                    y=py,
                    confidence=calibrate_point_confidence(image, (px, py)),
                    projection_matrix=projection,
                )
            )
        if obs_list:
            result[anchor_ref] = obs_list
    return result


def load_projection_map(poses_url: Optional[str], frame_paths: List[str]) -> Dict[object, List[List[float]]]:
    # 键同时支持 view_id 和帧序号，便于不同命名方式下对齐。
    candidates: List[Path] = []
    if poses_url:
        candidates.append(Path(poses_url))
    for p in frame_paths:
        fp = storage_service.path_within(storage_service.RECON_DIR, Path(p))
        if fp and fp.is_file():
            candidates.extend(sorted(fp.parent.glob("*pose*.json"), key=lambda x: x.stat().st_mtime, reverse=True))
            candidates.extend(sorted(fp.parent.glob("*camera*.json"), key=lambda x: x.stat().st_mtime, reverse=True))
            break
    for cand in candidates:
        path = storage_service.path_within(storage_service.RECON_DIR, cand)
        payload = storage_service.load_json(path) if path and path.suffix == ".json" else None
        if not payload:
            continue
        views = payload.get("views")
        if not isinstance(views, list):
            continue
        mapping: Dict[object, List[List[float]]] = {}
        for i, item in enumerate(views):
            if not isinstance(item, dict):
                continue
            pm = item.get("projection_matrix")
            if not (isinstance(pm, list) and len(pm) == 3):
                continue
            view_id = str(item.get("view_id") or f"view_{i}")
            mapping[view_id] = pm
            m = re.search(r"(\d+)$", view_id)
            if m:
                mapping[int(m.group(1))] = pm
        if mapping:
            return mapping
    return {}


def view_key_from_path(path: Path) -> str:
    stem = path.stem.lower()
    m = re.search(r"(\d+)$", stem)
    if m:
        return f"view_{int(m.group(1))}"
    return stem
