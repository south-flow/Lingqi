"""Recover and export a colored sparse point cloud from captured images."""

import shutil
from pathlib import Path

import numpy as np


def load_tool():
    import pycolmap

    return pycolmap


def available() -> bool:
    try:
        load_tool()
    except (ImportError, OSError):
        return False
    return True


def reconstruct_frames(frame_paths: list[str], work_dir: Path) -> tuple[dict, dict]:
    if len(frame_paths) < 4:
        raise ValueError("实物重建至少需要 4 张有重叠的不同视角照片。")

    colmap = load_tool()
    images_dir = work_dir / "images"
    models_dir = work_dir / "sparse"
    images_dir.mkdir(parents=True, exist_ok=True)
    models_dir.mkdir(exist_ok=True)
    selected = np.linspace(0, len(frame_paths) - 1, min(len(frame_paths), 48), dtype=int)
    frame_indices = {}
    for index in selected:
        path = Path(frame_paths[index])
        name = f"capture_{index:04d}{path.suffix.lower()}"
        shutil.copyfile(path, images_dir / name)
        frame_indices[name] = int(index)

    database = str(work_dir / "features.db")
    extraction = colmap.FeatureExtractionOptions()
    extraction.num_threads = 4
    extraction.max_image_size = 1600
    colmap.extract_features(
        database, str(images_dir), camera_model="PINHOLE",
        extraction_options=extraction, device=colmap.Device.cpu,
    )
    matching = colmap.FeatureMatchingOptions()
    matching.num_threads = 4
    colmap.match_exhaustive(database, matching_options=matching, device=colmap.Device.cpu)
    options = colmap.IncrementalPipelineOptions()
    options.num_threads = 4
    options.min_model_size = 3
    options.multiple_models = False
    models = colmap.incremental_mapping(database, str(images_dir), str(models_dir), options=options)
    if not models:
        raise ValueError("照片之间未找到足够的匹配。请保持设备不动，慢速环绕并确保相邻画面重叠。")
    model = max(models.values(), key=lambda item: item.num_reg_images())
    if model.num_reg_images() < 3 or model.num_points3D() < 16:
        raise ValueError("有效视角或重建点太少。请补拍多个有纹理、光照充足且相互重叠的角度。")
    return export_model(model, frame_indices)


def export_model(model, frame_indices: dict[str, int]) -> tuple[dict, dict]:
    points = list(model.points3D.values())
    original = np.array([point.xyz for point in points])
    lower, upper = np.percentile(original, [2, 98], axis=0)
    center = (lower + upper) / 2
    extent = float(np.max(upper - lower))
    if not np.isfinite(extent) or extent <= 0:
        raise ValueError("重建点云范围无效，请重新采集。")

    # Apply the same change of coordinates to both vertices and camera projections.
    scale = 0.85 / extent
    model_to_world = np.eye(4)
    model_to_world[:3, :3] /= scale
    model_to_world[:3, 3] = center
    coords = (original - center) * scale
    retained = np.flatnonzero(np.all(np.abs(coords) <= 1.15, axis=1))
    chosen = retained[np.linspace(0, len(retained) - 1, min(len(retained), 3500), dtype=int)]
    cloud = []
    for index in chosen:
        x, y, z = coords[index].tolist()
        r, g, b = points[index].color.tolist()
        cloud.append(dict(x=x, y=y, z=z, r=r, g=g, b=b))
    if len(cloud) < 16:
        raise ValueError("有效点云不足，请重新采集。")

    views = []
    for image in model.images.values():
        if not image.has_pose or image.name not in frame_indices:
            continue
        camera = model.cameras[image.camera_id]
        projection = camera.calibration_matrix() @ image.cam_from_world().matrix() @ model_to_world
        index = frame_indices[image.name]
        views.append({"view_id": f"view_{index}", "frame_index": index,
                      "image_width": camera.width, "image_height": camera.height,
                      "projection_matrix": projection.tolist()})
    views.sort(key=lambda view: view["frame_index"])

    asset = {
        "geometry_source": "colmap_sparse",
        "point_cloud": cloud,
        "faces": [],
        "edges": [],
        "control_anchors": [],
    }
    return asset, {"views": views, "source": "colmap_sparse"}
