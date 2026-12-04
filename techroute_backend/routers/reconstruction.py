"""重建路由：任务创建、状态查询与视角渲染。"""

import uuid
import re
import os
from pathlib import Path
from threading import Lock

from fastapi import APIRouter
from fastapi.responses import FileResponse
from PIL import Image

from ..schemas import (
    ApiErrorResponse,
    ApiSuccessResponse,
    Build3DRequest,
    ReconstructionCreateRequest,
    ReconstructionRenderViewsRequest,
)
from ..services.api_response import error_response, success_response
from ..services import recon_assets
from ..services import reconstruction_engine
from ..services import state as runtime
from ..services import storage as storage_service

router = APIRouter(tags=["reconstruction"])
_reconstruction_lock = Lock()

@router.post("/v1/reconstruction/instantsplat/build", response_model=ApiSuccessResponse)
def build_3d(request: Build3DRequest):
    # This legacy request contains no photographs: only a clearly labelled template
    # can be generated. Never claim that a Gaussian reconstruction was performed.
    req = ReconstructionCreateRequest(device_id="legacy_template", target_controls=request.target_controls, use_real_pipeline=False)
    task_id = str(uuid.uuid4())
    runtime.create_task(runtime.TASK_TYPE_RECONSTRUCTION, task_id, {
        "task_id": task_id, "status": "queued", "state": "queued",
        "created_at": runtime.now_ms(), "updated_at": runtime.now_ms(), "request": req.model_dump(),
    })
    run_reconstruction_task(task_id, req)
    task = runtime.get_task(task_id)
    if task.get("status") != "succeeded":
        return error_response(500, "template_build_failed", "Template generation failed.")
    result = task["result"]
    return success_response({"pipeline": request.pipeline, **result, "gaussian_count": 0,
        "point_summary": {"total_points": result["point_cloud_count"], "anchor_points": result["anchor_count"], "density_level": "template"}})


@router.get("/v2/reconstruction/{reconstruction_id}/artifacts/{kind}")
def reconstruction_artifact(reconstruction_id: str, kind: str):
    fields = {"model": ("model_path", "application/octet-stream"), "preview": ("preview_path", "image/png")}
    if kind not in fields:
        return error_response(404, "artifact_not_found", "Unknown artifact kind.")
    task = runtime.get_task_by_type(reconstruction_id, runtime.TASK_TYPE_RECONSTRUCTION)
    if not task:
        return error_response(404, "reconstruction_not_found", "Reconstruction not found.")
    if task.get("status") != "succeeded":
        return error_response(409, "reconstruction_not_ready", "Reconstruction is not complete.")
    field, media_type = fields[kind]
    result = task.get("result") or {}
    # Read older persisted tasks as well as newly created tasks.
    value = result.get(field) or result.get("model_url" if kind == "model" else "preview_image_url")
    path = storage_service.path_within(storage_service.RECON_DIR, Path(value)) if value else None
    if path is None or not path.is_file():
        return error_response(404, "artifact_not_found", "Artifact is unavailable.")
    return FileResponse(path, media_type=media_type, filename=path.name)


@router.get("/v2/reconstruction/jobs/{task_id}", response_model=ApiSuccessResponse, responses={404: {"model": ApiErrorResponse}})
def v2_reconstruction_status(task_id: str):
    t = runtime.get_task_by_type(task_id, runtime.TASK_TYPE_RECONSTRUCTION)
    if t is None:
        return error_response(404, "reconstruction_task_not_found", "Reconstruction task not found.", f"task_id={task_id}")
    return success_response(t)


@router.post(
    "/v2/reconstruction/{reconstruction_id}/render_views",
    response_model=ApiSuccessResponse,
    responses={404: {"model": ApiErrorResponse}, 409: {"model": ApiErrorResponse}},
)
def v2_reconstruction_render_views(reconstruction_id: str, payload: ReconstructionRenderViewsRequest):
    view_ids = [str(v) for v in payload.views if str(v).strip()]
    task = runtime.get_task_by_type(reconstruction_id, runtime.TASK_TYPE_RECONSTRUCTION)
    if task is None:
        return error_response(404, "reconstruction_not_found", "Reconstruction not found.", f"reconstruction_id={reconstruction_id}")
    result = task.get("result", {}) or {}
    req = task.get("request", {}) or {}
    frame_paths = result.get("frame_paths") or req.get("frame_paths") or []
    if not frame_paths:
        return error_response(409, "reconstruction_no_frames", "No frames available for rendering.", f"reconstruction_id={reconstruction_id}")

    device_id = req.get("device_id", "")
    real_geometry = result.get("geometry_source") in {"colmap_sparse", "colmap_dense_mesh"}
    rendered_images = {} if real_geometry else collect_rendered_view_images(device_id=device_id, explicit_dir=result.get("output_dir"))
    pose_views = load_pose_views(result.get("poses_url"), device_id)
    views_by_id = {view["view_id"]: view for view in pose_views}
    if not view_ids:
        if pose_views:
            stride = max(1, (len(pose_views) + 11) // 12)
            view_ids = [view["view_id"] for view in pose_views[::stride][:12]]
        else:
            view_ids = [f"view_{i}" for i in range(min(12, len(frame_paths)))]

    rendered = []
    for view_id in view_ids:
        pose = views_by_id.get(view_id)
        if real_geometry and pose is None:
            continue
        # 优先使用重建产出的渲染图；没有时退回原始帧，保证接口始终可返回视图。
        frame_path = None
        img = None
        idx = 0
        key_direct = view_id.lower()
        if key_direct in rendered_images:
            frame_path = rendered_images[key_direct]
        elif view_id in rendered_images:
            frame_path = rendered_images[view_id]
        else:
            m = re.search(r"(\d+)$", view_id)
            if m and f"view_{int(m.group(1))}" in rendered_images:
                frame_path = rendered_images[f"view_{int(m.group(1))}"]
        if frame_path is None:
            idx = resolve_view_index(view_id, len(frame_paths))
            frame_path = Path(frame_paths[idx])
        frame_path = storage_service.path_within(storage_service.RECON_DIR, frame_path)
        if frame_path is None or not frame_path.is_file():
            continue
        try:
            with Image.open(frame_path) as source:
                img = source.convert("RGB")
        except Exception:
            continue
        target_w = 768
        orig_w, orig_h = img.size
        target_h = max(1 if real_geometry else 256, int(round(orig_h * target_w / orig_w)))
        img = img.resize((target_w, target_h), Image.BILINEAR)
        pm = pose["projection_matrix"] if pose else None
        if real_geometry and pm:
            factors = (target_w / (pose.get("image_width") or orig_w), target_h / (pose.get("image_height") or orig_h), 1.0)
            pm = [[value * factor for value in row] for row, factor in zip(pm, factors)]
        if pm is None and pose_views:
            pm = pose_views[idx % len(pose_views)].get("projection_matrix")
        rendered.append(
            {
                "view_id": view_id,
                "image_b64": storage_service.encode_pil_to_b64(img, fmt="PNG"),
                "image_width": img.size[0],
                "image_height": img.size[1],
                "projection_matrix": pm,
                "source_frame_path": str(frame_path),
                "source_type": "rendered_view" if str(frame_path) in {str(v) for v in rendered_images.values()} else "raw_frame",
            }
        )
    return success_response({"reconstruction_id": reconstruction_id, "views": rendered, "status": "ok"})


@router.get("/v2/reconstruction/{reconstruction_id}/mesh", response_model=ApiSuccessResponse, responses={404: {"model": ApiErrorResponse}})
def v2_reconstruction_mesh(reconstruction_id: str):
    task = runtime.get_task_by_type(reconstruction_id, runtime.TASK_TYPE_RECONSTRUCTION)
    if task is None:
        return error_response(404, "reconstruction_not_found", "Reconstruction not found.", f"reconstruction_id={reconstruction_id}")
    result = task.get("result", {}) or {}
    mesh_data = result.get("mesh_data")
    if mesh_data is None and result.get("mesh_url"):
        path = storage_service.path_within(storage_service.RECON_DIR, Path(result["mesh_url"]))
        if path:
            mesh_data = storage_service.load_json(path)
    if mesh_data is None:
        return error_response(404, "reconstruction_asset_not_found", "The reconstruction has no available asset.")
    return success_response({"reconstruction_id": reconstruction_id, "mesh_data": mesh_data})


@router.post("/v2/reconstruction/jobs", response_model=ApiSuccessResponse, responses={400: {"model": ApiErrorResponse}})
def v2_reconstruction_create(request: ReconstructionCreateRequest):
    if request.run_command or request.output_dir:
        return error_response(400, "local_reconstruction_only", "Reconstruction tools and output are configured on the server.")
    for frame_path in request.frame_paths:
        path = storage_service.path_within(storage_service.RECON_DIR, Path(frame_path))
        if not path or not path.is_file() or path.suffix.lower() not in {".jpg", ".jpeg", ".png"}:
            return error_response(400, "invalid_frame_path", "Frame references must point to saved reconstruction images.")
    if len(request.frame_paths) + len(request.frame_data_urls) > 240:
        return error_response(400, "too_many_frames", "Use up to 240 images per reconstruction.")
    if sum(map(len, request.frame_data_urls)) > 256_000_000:
        return error_response(413, "frames_too_large", "Total encoded images must not exceed 256 MB.")
    if any(len(data) > 12_000_000 or not data.startswith(("data:image/jpeg;base64,", "data:image/png;base64,")) for data in request.frame_data_urls):
        return error_response(400, "invalid_frame", "Use JPEG or PNG data URLs, up to 9 MB per image.")
    if request.use_real_pipeline:
        if not reconstruction_engine.available():
            return error_response(503, "reconstruction_unavailable", "真实 3D 重建不可用：后端 PyCOLMAP 未安装或无法加载。请修复后端依赖后重试。")
        if len(request.frame_paths) + len(request.frame_data_urls) < 4:
            return error_response(400, "insufficient_views", "实物重建至少需要 4 张有重叠的不同视角照片。")
    task_id = str(uuid.uuid4())
    safe_dump = request.model_dump(exclude={"run_command", "output_dir", "frame_data_urls"})
    runtime.create_task(
        runtime.TASK_TYPE_RECONSTRUCTION,
        task_id,
        {
            "task_id": task_id,
            "status": "queued",
            "state": "queued",
            "created_at": runtime.now_ms(),
            "updated_at": runtime.now_ms(),
            "request": safe_dump,
        },
    )
    runtime.executor.submit(run_reconstruction_task, task_id, request)
    return success_response({"task_id": task_id, "status": "queued"})


def run_reconstruction_task(task_id: str, req: ReconstructionCreateRequest) -> None:
    runtime.update_task(task_id, {"status": "running", "state": "running"})
    out_dir = storage_service.RECON_DIR / task_id
    model_id = str(uuid.uuid4())[:8]
    model_path = out_dir / f"{model_id}.ply"
    preview_path = out_dir / f"{model_id}.png"
    pose_path = out_dir / f"{model_id}_poses.json"
    mesh_path = out_dir / f"{model_id}_mesh.json"
    try:
        out_dir.mkdir(parents=True, exist_ok=True)
        frame_paths = list(req.frame_paths)
        for idx, data_url in enumerate(req.frame_data_urls):
            if not data_url.startswith(("data:image/jpeg;base64,", "data:image/png;base64,")) or len(data_url) > 12_000_000:
                raise ValueError("仅支持每帧不超过 9 MB 的 JPEG 或 PNG 图片。")
            _, b64 = data_url.split(",", 1)
            img = storage_service.decode_b64_to_pil(b64)
            fp = out_dir / f"frame_{idx:04d}.jpg"
            img.save(fp, format="JPEG", quality=90)
            frame_paths.append(str(fp))
        mode = os.environ.get("TECHROUTE_BACKEND_MODE")
        real_geometry = req.use_real_pipeline
        if real_geometry:
            with _reconstruction_lock:
                asset, poses = reconstruction_engine.reconstruct_frames(frame_paths, out_dir / "colmap",
                    surface=req.reconstruction_quality == 'surface', target_box=req.target_box,
                    capture_mode=req.capture_mode,
                    progress=lambda stage, percent, message: runtime.update_task(task_id,
                        {'stage':stage,'progress':percent,'message':message}))
        else:
            asset = recon_assets.build_procedural_3d_asset(
                device_id=req.device_id, target_controls=max(1, min(64, req.target_controls)), frame_paths=frame_paths,
            )
            poses = recon_assets.generate_orbit_poses(req.device_id)
        geometry_source = asset.get("geometry_source", "template")
        point_cloud = asset["point_cloud"]
        anchors = asset["control_anchors"]
        recon_assets.write_ply_asset(model_path, asset)
        recon_assets.render_asset_preview_png(asset, preview_path)
        storage_service.save_json(pose_path, poses)
        storage_service.save_json(mesh_path, asset)
        runtime.update_task(
            task_id,
            {
                "status": "succeeded",
                "state": "done",
                "stage": "complete", "progress": 100,
                "result": {
                    "reconstruction_id": task_id,
                    "geometry_source": geometry_source,
                    "quality": asset.get('quality', {}),
                    "anchor_localization": real_geometry and mode == "full",
                    "archetype": asset.get("archetype"),
                    "point_cloud_count": len(point_cloud),
                    "anchor_count": len(anchors),
                    "anchors": anchors,
                    "mesh_data": asset,
                    "model_url": f"/v2/reconstruction/{task_id}/artifacts/model",
                    "preview_image_url": f"/v2/reconstruction/{task_id}/artifacts/preview",
                    "model_path": str(model_path),
                    "preview_path": str(preview_path),
                    "poses_url": str(pose_path),
                    "mesh_url": str(mesh_path),
                    "output_dir": str(out_dir),
                    "frame_paths": frame_paths,
                },
            },
        )
    except Exception as e:
        runtime.update_task(task_id, {"status": "failed", "state": "error", "error": str(e)[:500]})


def resolve_view_index(view_id: str, view_count: int) -> int:
    if view_count <= 0:
        return 0
    m = re.search(r"(\d+)$", view_id or "")
    if m:
        return int(m.group(1)) % view_count
    return abs(hash(view_id)) % view_count


def collect_rendered_view_images(device_id: str, explicit_dir=None):
    candidates = []
    if explicit_dir:
        task_dir = storage_service.path_within(storage_service.RECON_DIR, Path(explicit_dir))
        if task_dir:
            candidates.append(task_dir)
    dev_dir = storage_service.record_path(storage_service.RECON_DIR, device_id)
    if dev_dir and dev_dir.is_dir():
        candidates.append(dev_dir)
    images = {}
    for root in candidates:
        if not root.exists():
            continue
        files = sorted([p for p in root.glob("*.png")] + [p for p in root.glob("*.jpg")] + [p for p in root.glob("*.jpeg")], key=lambda p: p.stat().st_mtime, reverse=True)
        for p in files:
            stem = p.stem.lower()
            m = re.search(r"(?:render_)?(?:novel_)?view[_\-]?(\d+)$", stem)
            if m:
                images[f"view_{int(m.group(1))}"] = p
            else:
                images[stem] = p
        if images:
            break
    return images


def load_pose_views(poses_url: str, device_id: str):
    candidates = []
    if poses_url:
        candidates.append(Path(poses_url))
    dev_dir = storage_service.record_path(storage_service.RECON_DIR, device_id)
    if dev_dir and dev_dir.is_dir():
        candidates.extend(sorted(dev_dir.glob("*pose*.json"), key=lambda p: p.stat().st_mtime, reverse=True))
        candidates.extend(sorted(dev_dir.glob("*camera*.json"), key=lambda p: p.stat().st_mtime, reverse=True))
    for p in candidates:
        path = storage_service.path_within(storage_service.RECON_DIR, p)
        payload = storage_service.load_json(path) if path else None
        if not payload:
            continue
        views = payload.get("views")
        if isinstance(views, list) and views:
            normalized = []
            for i, v in enumerate(views):
                if not isinstance(v, dict):
                    continue
                P = v.get("projection_matrix")
                if isinstance(P, list) and len(P) == 3:
                    normalized.append({"view_id": str(v.get("view_id") or f"view_{i}"), "projection_matrix": P,
                                       "image_width": v.get("image_width"), "image_height": v.get("image_height")})
            if normalized:
                return normalized
    return []
