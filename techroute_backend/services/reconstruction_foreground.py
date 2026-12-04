"""Foreground-only SfM preparation for a fixed-camera turntable capture."""
import json
import os
from pathlib import Path

import cv2
import numpy as np

from .reconstruction_surface import read_image


def consistent_turntable_frames(paths, target_box):
    """Exclude scene outliers only in explicit fixed-camera mode; retain originals."""
    samples = []
    x0, y0, x1, y1 = target_box
    outside = np.ones((64, 48), bool)
    outside[int(y0*64):int(y1*64), int(x0*48):int(x1*48)] = False
    for path in paths:
        image = cv2.resize(read_image(path), (48, 64))
        samples.append(image[outside].astype(np.float32)/255)
    samples = np.asarray(samples)
    reference = np.median(samples, axis=0)
    distances = np.mean(np.abs(samples-reference), axis=(1, 2))
    middle = np.median(distances)
    cutoff = middle + max(.08, 6*float(np.median(np.abs(distances-middle))))
    kept = np.flatnonzero(distances <= cutoff).tolist()
    excluded = np.flatnonzero(distances > cutoff).tolist()
    if len(kept) < 4:
        raise ValueError('转台拍摄的固定背景不一致，请单独提交同一摆放位置的照片。')
    return kept, dict(excluded_scene_frames=excluded, background_distance_threshold=float(cutoff))


def prepare_target_masks(images_dir, names, target_box, out_dir, progress=None):
    """Run local SAM2 once per selected view, before any feature extraction."""
    import torch
    from . import model_runtime
    checkpoint = Path(os.environ.get('TECHROUTE_RECON_SAM2_CKPT', str(
        Path(__file__).resolve().parents[3]/'inference/sam2_ascend/weights/sam2.1_hiera_large.pt')))
    if not checkpoint.is_file() or model_runtime.build_sam2 is None:
        raise ValueError('转台建模需要本地 SAM2 分割权重，请配置 TECHROUTE_RECON_SAM2_CKPT。')
    config = os.environ.get('TECHROUTE_RECON_SAM2_CFG', 'configs/sam2.1/sam2.1_hiera_l.yaml')
    # A dedicated predictor avoids changing the realtime service's shared state.
    torch.set_num_threads(4)
    model = model_runtime.build_sam2(config, str(checkpoint), device='cpu',
                                    hydra_overrides_extra=['++model.image_size=512'])
    predictor = model_runtime.SAM2ImagePredictor(model)
    # Bundled SAM2 predictor hardcodes the 1024px backbone shapes. Match the
    # configured encoder strides when using this CPU 512px reconstruction path.
    predictor._bb_feat_sizes = [(model.image_size//stride, model.image_size//stride) for stride in (4,8,16)]
    masks_dir = out_dir/'foreground_masks'; masks_dir.mkdir(exist_ok=True)
    summary = []
    previous_box = None
    skipped = []
    accepted = []
    for index, name in enumerate(names):
        if progress: progress('foreground_masks', 5+int(19*index/len(names)), f'正在分离转台目标 {index+1}/{len(names)}')
        image = read_image(images_dir/name)
        h, w = image.shape[:2]
        with torch.inference_mode():
            predictor.set_image(image[:, :, ::-1].copy())
            masks, scores, _ = predictor.predict(box=np.asarray(target_box)*[w,h,w,h], multimask_output=False)
            area=float((masks[0]>0).mean())
            if (not .01 < area < .65 or float(scores[0]) < .5) and previous_box is not None:
                # Neighboring turntable frames share image-space target position.
                masks, scores, _ = predictor.predict(box=previous_box*[w,h,w,h], multimask_output=False)
        mask = (masks[0] > 0).astype(np.uint8)
        area = float(mask.mean())
        if not .01 < area < .65 or float(scores[0]) < .5:
            skipped.append(name)
            continue
        ys,xs=np.nonzero(mask)
        previous_box=np.clip(np.array([xs.min()/w-.04,ys.min()/h-.04,xs.max()/w+.04,ys.max()/h+.04]),0,1)
        # COLMAP requires masks at original image dimensions and image-name.png.
        source = cv2.imdecode(np.fromfile(images_dir/name, np.uint8), cv2.IMREAD_COLOR)
        full_mask = cv2.resize(mask, (source.shape[1],source.shape[0]), interpolation=cv2.INTER_NEAREST)
        cv2.imencode('.png', full_mask*255)[1].tofile(masks_dir/(name+'.png'))
        preview = image.copy(); preview[mask==0] //= 5
        cv2.imencode('.jpg', preview)[1].tofile(masks_dir/(name+'.jpg'))
        summary.append(dict(name=name, score=float(scores[0]), area=area))
        accepted.append(name)
        (out_dir/'foreground_report.json').write_text(json.dumps(dict(views=summary,skipped=skipped),indent=2),encoding='utf-8')
    if len(accepted)<max(4,int(len(names)*.75)):
        raise ValueError(f'仅 {len(accepted)}/{len(names)} 个视角的目标分割可靠，无法完成本次转台建模。')
    (out_dir/'foreground_report.json').write_text(json.dumps(dict(views=summary,skipped=skipped),indent=2),encoding='utf-8')
    return masks_dir, accepted, skipped
