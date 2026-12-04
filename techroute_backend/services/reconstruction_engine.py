"""Recover cameras, foreground stereo surfaces and calibrated display assets."""

import shutil
from pathlib import Path

import numpy as np
from PIL import Image


def load_tool():
    import pycolmap

    return pycolmap


def available() -> bool:
    try:
        load_tool()
    except (ImportError, OSError, RuntimeError):
        return False
    return True


def reconstruct_frames(frame_paths: list[str], work_dir: Path, *, surface=True,
                       target_box=(.25,.20,.75,.80), progress=None, capture_mode='orbit') -> tuple[dict, dict]:
    if len(frame_paths) < 4:
        raise ValueError("实物重建至少需要 4 张有重叠的不同视角照片。")

    colmap = load_tool()
    if surface:
        try:
            from .reconstruction_surface import build_surface, inspect_capture
        except (ImportError, OSError) as exc:
            raise RuntimeError('稠密重建依赖无法加载，请安装 techroute_backend/requirements-full.txt。') from exc
    emit = progress or (lambda *args: None)
    images_dir = work_dir / "images"
    models_dir = work_dir / "sparse"
    images_dir.mkdir(parents=True, exist_ok=True)
    models_dir.mkdir(exist_ok=True)
    if capture_mode not in ('orbit','turntable'):
        raise ValueError('Unsupported capture mode')
    source_indices = list(range(len(frame_paths)))
    capture_filter = {}
    if capture_mode == 'turntable':
        from .reconstruction_foreground import consistent_turntable_frames
        source_indices, capture_filter = consistent_turntable_frames(frame_paths,target_box)
    if surface:
        emit('capture_check',5,'正在检查目标纹理与分割，避免无效的长时间计算')
        capture_quality=inspect_capture(frame_paths[source_indices[0]],target_box,work_dir)
    if capture_mode == 'orbit':
        emit('feature_extraction',10,'正在提取照片特征')
    selected = np.asarray(source_indices)[np.linspace(0, len(source_indices)-1, min(len(source_indices),48), dtype=int)]
    frame_indices = {}
    image_sizes = set()
    for index in selected:
        path = Path(frame_paths[index])
        name = f"capture_{index:04d}{path.suffix.lower()}"
        shutil.copyfile(path, images_dir / name)
        with Image.open(path) as source:
            image_sizes.add(source.size)
        frame_indices[name] = int(index)

    database = str(work_dir / "features.db")
    extraction = colmap.FeatureExtractionOptions()
    extraction.num_threads = 4
    extraction.max_image_size = 1600
    reader = colmap.ImageReaderOptions()
    reader.camera_model = "PINHOLE"
    foreground_masks = None
    if capture_mode == 'turntable':
        from .reconstruction_foreground import prepare_target_masks
        foreground_masks, accepted, skipped = prepare_target_masks(images_dir,list(frame_indices),target_box,work_dir,emit)
        frame_indices = {name:index for name,index in frame_indices.items() if name in accepted}
        capture_filter['skipped_segmentation_frames'] = skipped
        reader.mask_path = foreground_masks
        emit('feature_extraction',25,'正在只提取目标内部特征，排除固定背景')
    colmap.extract_features(
        database, str(images_dir), image_names=list(frame_indices), reader_options=reader,
        camera_mode=colmap.CameraMode.SINGLE if len(image_sizes)==1 else colmap.CameraMode.AUTO,
        extraction_options=extraction, device=colmap.Device.cpu,
    )
    matching = colmap.FeatureMatchingOptions()
    emit('feature_matching',30,'正在匹配照片，CPU 计算可能需要几分钟')
    matching.num_threads = 4
    if capture_mode == 'turntable':
        # Repeated packaging on opposite sides can pass geometric verification
        # yet collapse a turntable sequence onto the wrong face. Keep temporal
        # overlap instead of connecting every visually similar pair.
        pairing = colmap.SequentialPairingOptions()
        pairing.overlap = 4
        pairing.quadratic_overlap = False
        pairing.loop_detection = False
        colmap.match_sequential(database, matching_options=matching,
                                pairing_options=pairing, device=colmap.Device.cpu)
    else:
        colmap.match_exhaustive(database, matching_options=matching, device=colmap.Device.cpu)
    options = colmap.IncrementalPipelineOptions()
    options.num_threads = 4
    options.min_model_size = 3
    options.multiple_models = False
    emit('camera_recovery',50,'正在恢复相机位置与稀疏结构')
    models = colmap.incremental_mapping(database, str(images_dir), str(models_dir), options=options)
    if not models:
        guidance = ('请固定手机，缓慢转动物体并确保相邻画面重叠。' if capture_mode == 'turntable'
                    else '请保持设备不动，慢速环绕并确保相邻画面重叠。')
        raise ValueError('照片之间未找到足够的匹配。' + guidance)
    model = max(models.values(), key=lambda item: item.num_reg_images())
    if model.num_reg_images() < 3 or model.num_points3D() < 16:
        raise ValueError("有效视角或重建点太少。请补拍多个有纹理、光照充足且相互重叠的角度。")
    if surface:
        geometry = build_surface(model, images_dir, frame_indices, work_dir, target_box, emit, len(frame_paths), foreground_masks)
        geometry[3]['capture_check']=capture_quality
        geometry[3]['capture_mode']=capture_mode
        geometry[3]['matching_strategy']='sequential_overlap_4' if capture_mode == 'turntable' else 'exhaustive'
        geometry[3].update(capture_filter)
        if capture_filter.get('excluded_scene_frames'):
            geometry[3]['coverage']['warnings'].append(f"已排除 {len(capture_filter['excluded_scene_frames'])} 张背景不一致照片，原文件仍保留。")
        if capture_filter.get('skipped_segmentation_frames'):
            geometry[3]['coverage']['warnings'].append(f"已跳过 {len(capture_filter['skipped_segmentation_frames'])} 个分割不可靠的视角。")
        asset, poses = export_model(model, frame_indices, geometry)
        from .reconstruction_planar import add_planar_textures
        emit('photo_texture', 95, '正在校验平面结构并映射原始照片纹理')
        asset = add_planar_textures(asset, model, geometry, images_dir, foreground_masks)
        return asset, poses
    return export_model(model, frame_indices)


def export_model(model, frame_indices: dict[str, int], geometry=None) -> tuple[dict, dict]:
    points = list(model.points3D.values())
    original = np.array([point.xyz for point in points]) if geometry is None else geometry[0]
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
    retained = np.flatnonzero(np.all(np.abs(coords) <= 1.15, axis=1)) if geometry is None else np.arange(len(coords))
    # Preserve recovered detail; sampling by point insertion order discarded thin
    # structures even when COLMAP had successfully reconstructed them.
    chosen = retained
    cloud = []
    for index in chosen:
        x, y, z = coords[index].tolist()
        r, g, b = points[index].color.tolist() if geometry is None else geometry[1][index].tolist()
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

    source = 'colmap_sparse' if geometry is None else 'colmap_dense_mesh'
    faces = [] if geometry is None else [dict(verts=coords[tri].tolist(),
        color=(geometry[4][i] if len(geometry)>4 else np.mean(geometry[1][tri],axis=0).astype(int)).tolist(),
        label='observed_surface') for i,tri in enumerate(geometry[2])]
    asset = {
        "geometry_source": source,
        "point_cloud": cloud,
        "faces": faces,
        "triangles": [] if geometry is None else geometry[2].tolist(),
        "edges": [],
        "control_anchors": [],
        "quality": {
            "recovered_points": len(points),
            "exported_points": len(cloud),
            "filtered_points": len(points) - len(cloud) if geometry is None else 0,
            "registered_views": len(views),
            "input_views": len(frame_indices),
            "representation": "sparse_point_cloud" if geometry is None else 'observed_surface_mesh',
            "triangle_count": len(faces),
            **({} if geometry is None else geometry[3]),
        },
    }
    return asset, {"views": views, "source": source}
