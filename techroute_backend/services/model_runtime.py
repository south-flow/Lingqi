"""模型运行时：Molmo2 / 云端 VLM Grounding 与本地 GPU SAM 2.1 分割跟踪封装。"""

import base64
import io
import json
import os
import re
import sys
import threading
import types
from pathlib import Path
from typing import Dict, List, Optional, Tuple

import numpy as np
import torch
from PIL import Image

from . import llm as llm_service

PROJECT_ROOT = Path(__file__).resolve().parent.parent.parent
DEFAULT_MOLMO2_REPO = str(PROJECT_ROOT / "molmo2-main")
DEFAULT_SAM2_REPO = str(PROJECT_ROOT / "sam2-main")
MOLMO2_REPO = os.environ.get("MOLMO2_REPO", DEFAULT_MOLMO2_REPO)
SAM2_REPO = os.environ.get("SAM2_REPO", DEFAULT_SAM2_REPO)
if MOLMO2_REPO not in sys.path:
    # 兼容仓库内本地子模块导入。
    sys.path.insert(0, MOLMO2_REPO)
if SAM2_REPO not in sys.path:
    sys.path.insert(0, SAM2_REPO)

# sam2/modeling/backbones/hieradet.py 仅用到 iopath.common.file_io.g_pathmgr，未安装 iopath 时注入兼容垫片。
try:
    import iopath.common.file_io  # noqa: F401
except Exception:
    if "iopath" not in sys.modules:
        _m_iopath = types.ModuleType("iopath")
        _m_common = types.ModuleType("iopath.common")
        _m_file_io = types.ModuleType("iopath.common.file_io")
        _m_file_io.g_pathmgr = types.SimpleNamespace(open=open, exists=os.path.exists)
        sys.modules["iopath"] = _m_iopath
        sys.modules["iopath.common"] = _m_common
        sys.modules["iopath.common.file_io"] = _m_file_io

try:
    from sam2.build_sam import build_sam2, build_sam2_video_predictor
    from sam2.sam2_image_predictor import SAM2ImagePredictor
except Exception:
    build_sam2 = None
    build_sam2_video_predictor = None
    SAM2ImagePredictor = None

try:
    from transformers import AutoModelForImageTextToText, AutoProcessor
except Exception:
    AutoModelForImageTextToText = None
    AutoProcessor = None

DISABLE_MODEL_LOAD = os.environ.get("TECHROUTE_DISABLE_MODEL_LOAD", "").strip().lower() in {"1", "true", "yes"}
ENABLE_LOCAL_MOLMO = os.environ.get("TECHROUTE_ENABLE_LOCAL_MOLMO", "").strip().lower() in {"1", "true", "yes"}
device = torch.device("cuda" if torch.cuda.is_available() else "cpu")
molmo_model_name = os.environ.get("MOLMO_HF_MODEL", "allenai/MolmoPoint-8B")

_SMALL_CFG = "configs/sam2.1/sam2.1_hiera_s.yaml"
_SMALL_CKPT = Path(SAM2_REPO) / "checkpoints" / "sam2.1_hiera_small.pt"
_LARGE_CFG = "configs/sam2.1/sam2.1_hiera_l.yaml"
_LARGE_CKPT = Path(SAM2_REPO) / "checkpoints" / "sam2.1_hiera_large.pt"

if os.environ.get("SAM2_CFG") and os.environ.get("SAM2_CKPT"):
    sam2_cfg = os.environ["SAM2_CFG"]
    sam2_ckpt = os.environ["SAM2_CKPT"]
elif _SMALL_CKPT.exists() or not _LARGE_CKPT.exists():
    sam2_cfg = os.environ.get("SAM2_CFG", _SMALL_CFG)
    sam2_ckpt = os.environ.get("SAM2_CKPT", str(_SMALL_CKPT))
else:
    sam2_cfg = os.environ.get("SAM2_CFG", _LARGE_CFG)
    sam2_ckpt = os.environ.get("SAM2_CKPT", str(_LARGE_CKPT))

molmo_processor = None
molmo_model = None
sam2_image_predictor = None
sam2_video_predictor = None
_sam2_lock = threading.Lock()
model_init_error = {"molmo2": "", "sam2": ""}


def get_runtime_status() -> Dict[str, object]:
    ckpt_path = Path(sam2_ckpt)
    return {
        "device": str(device),
        "cuda_available": bool(torch.cuda.is_available()),
        "molmo2_model": molmo_model_name,
        "molmo2_loaded": molmo_model is not None,
        "local_molmo_enabled": ENABLE_LOCAL_MOLMO,
        "sam2_cfg": sam2_cfg,
        "sam2_ckpt": str(ckpt_path),
        "sam2_ckpt_exists": ckpt_path.exists() and ckpt_path.stat().st_size > 1_000_000,
        "sam2_loaded": sam2_image_predictor is not None,
        "init_error": dict(model_init_error),
    }


def parse_first_point(text: str) -> Optional[Tuple[float, float]]:
    nums = re.findall(r"[-+]?\d*\.\d+|[-+]?\d+", text)
    if len(nums) >= 2:
        return float(nums[0]), float(nums[1])
    return None


def check_local_molmo_files() -> None:
    model_dir = Path(molmo_model_name)
    if not (model_dir / "config.json").is_file():
        raise FileNotFoundError("Missing local MolmoPoint config")
    index = model_dir / "model.safetensors.index.json"
    if index.is_file():
        weight_files = set(json.loads(index.read_text(encoding="utf-8"))["weight_map"].values())
    else:
        weight_files = {"model.safetensors"}
    if not weight_files or not all((model_dir / name).is_file() for name in weight_files):
        raise FileNotFoundError("Missing local MolmoPoint weights")


def ensure_molmo_loaded() -> None:
    global molmo_processor, molmo_model
    if molmo_processor is not None and molmo_model is not None:
        return
    if DISABLE_MODEL_LOAD:
        model_init_error["molmo2"] = "disabled_by_config"
        raise RuntimeError("molmo2_disabled")
    if AutoProcessor is None or AutoModelForImageTextToText is None:
        model_init_error["molmo2"] = "transformers_import_failed"
        raise RuntimeError("molmo2_dependencies_missing")
    check_local_molmo_files()
    molmo_processor = AutoProcessor.from_pretrained(
        molmo_model_name, trust_remote_code=True, padding_side="left", local_files_only=True
    )
    molmo_model = AutoModelForImageTextToText.from_pretrained(
        molmo_model_name,
        trust_remote_code=True,
        device_map="auto" if torch.cuda.is_available() else None,
        torch_dtype="auto",
        local_files_only=True,
    )


def ensure_sam2_loaded() -> None:
    global sam2_image_predictor, sam2_video_predictor
    if sam2_image_predictor is not None:
        return
    with _sam2_lock:
        if sam2_image_predictor is not None:
            return
        if DISABLE_MODEL_LOAD:
            model_init_error["sam2"] = "disabled_by_config"
            raise RuntimeError("sam2_disabled")
        if build_sam2 is None or SAM2ImagePredictor is None:
            model_init_error["sam2"] = "sam2_import_failed"
            raise RuntimeError("sam2_dependencies_missing")
        ckpt_path = Path(sam2_ckpt)
        if not ckpt_path.exists():
            model_init_error["sam2"] = f"ckpt_missing:{ckpt_path}"
            raise FileNotFoundError(f"sam2_ckpt_missing: {ckpt_path}")
        try:
            model = build_sam2(sam2_cfg, str(ckpt_path), device=device)
            sam2_image_predictor = SAM2ImagePredictor(model)
            model_init_error["sam2"] = ""
        except Exception as e:
            model_init_error["sam2"] = str(e)[:200]
            raise


def molmo_ground_point(image: Image.Image, prompt: str) -> Optional[Tuple[float, float]]:
    ensure_molmo_loaded()
    messages = [{"role": "user", "content": [{"type": "text", "text": prompt}, {"type": "image", "image": image}]}]
    inputs = molmo_processor.apply_chat_template(
        messages,
        tokenize=True,
        add_generation_prompt=True,
        return_tensors="pt",
        return_dict=True,
        padding=True,
        return_pointing_metadata=True,
    )
    metadata = inputs.pop("metadata", None)
    inputs = {k: v.to(device) for k, v in inputs.items()}
    with torch.inference_mode():
        kwargs = {"max_new_tokens": 128}
        if hasattr(molmo_model, "build_logit_processor_from_inputs"):
            kwargs["logits_processor"] = molmo_model.build_logit_processor_from_inputs(inputs)
        output = molmo_model.generate(**inputs, **kwargs)
    generated_tokens = output[:, inputs["input_ids"].shape[1] :]
    generated_text = molmo_processor.post_process_image_text_to_text(
        generated_tokens, skip_special_tokens=False, clean_up_tokenization_spaces=False
    )[0]
    if metadata is not None and hasattr(molmo_model, "extract_image_points"):
        points = molmo_model.extract_image_points(
            generated_text, metadata["token_pooling"], metadata["subpatch_mapping"], metadata["image_sizes"]
        )
        if points:
            _, _, x, y = points[0]
            return float(x), float(y)
    return parse_first_point(generated_text)


def encode_pil_jpeg_data_url(image: Image.Image, max_side: int = 768) -> str:
    rgb = image.convert("RGB")
    w, h = rgb.size
    if max(w, h) > max_side and max(w, h) > 0:
        scale = max_side / float(max(w, h))
        rgb = rgb.resize((max(1, int(round(w * scale))), max(1, int(round(h * scale)))), Image.BILINEAR)
    buf = io.BytesIO()
    rgb.save(buf, format="JPEG", quality=82)
    b64 = base64.b64encode(buf.getvalue()).decode("ascii")
    return f"data:image/jpeg;base64,{b64}"


def _parse_vlm_point(raw_text: str, width: int, height: int) -> Optional[Tuple[float, float]]:
    if not raw_text:
        return None
    text = raw_text.strip()
    start = text.find("{")
    end = text.rfind("}")
    if start >= 0 and end > start:
        try:
            obj = json.loads(text[start : end + 1])
            pt = obj.get("point_norm") or obj.get("point") or obj.get("center_norm")
            if isinstance(pt, (list, tuple)) and len(pt) >= 2:
                nx, ny = float(pt[0]), float(pt[1])
                if nx > 1.0 or ny > 1.0:
                    if nx <= 1000.0 and ny <= 1000.0 and width > 0 and height > 0:
                        # 兼容部分模型输出的 0-1000 归一化坐标与像素坐标。
                        if max(nx, ny) > max(width, height):
                            nx, ny = nx / 1000.0, ny / 1000.0
                        else:
                            return (
                                max(0.0, min(float(max(0, width - 1)), nx)),
                                max(0.0, min(float(max(0, height - 1)), ny)),
                            )
                return (
                    max(0.0, min(float(max(0, width - 1)), nx * width)),
                    max(0.0, min(float(max(0, height - 1)), ny * height)),
                )
            bbox = obj.get("bbox_norm") or obj.get("bbox")
            if isinstance(bbox, (list, tuple)) and len(bbox) >= 4:
                cx = 0.5 * (float(bbox[0]) + float(bbox[2]))
                cy = 0.5 * (float(bbox[1]) + float(bbox[3]))
                if cx <= 1.0 and cy <= 1.0:
                    cx *= width
                    cy *= height
                return (
                    max(0.0, min(float(max(0, width - 1)), cx)),
                    max(0.0, min(float(max(0, height - 1)), cy)),
                )
        except Exception:
            pass
    parsed = parse_first_point(text)
    if parsed is None:
        return None
    px, py = parsed
    if 0.0 <= px <= 1.0 and 0.0 <= py <= 1.0:
        px *= width
        py *= height
    return (
        max(0.0, min(float(max(0, width - 1)), px)),
        max(0.0, min(float(max(0, height - 1)), py)),
    )


def cloud_vlm_ground_point(
    image: Image.Image,
    prompt: str,
    control: str = "",
    spatial_description: str = "",
) -> Optional[Tuple[float, float]]:
    if not llm_service.is_configured():
        return None
    w, h = image.size
    data_url = encode_pil_jpeg_data_url(image)
    instruction = (
        f"请在这张设备画面中定位目标控件：{control or prompt}。"
        f"空间位置参考：{spatial_description or '无'}。"
        f"原始描述：{prompt}。"
        '只输出严格 JSON：{"point_norm":[nx,ny],"bbox_norm":[x1,y1,x2,y2],"confidence":0.9}，其中所有坐标为 0 到 1 之间的小数。'
    )
    payload = {
        "model": llm_service.vlm_model,
        "temperature": 0.1,
        "messages": [
            {"role": "system", "content": "你是精确的视觉控件定位助手，只返回合法 JSON。"},
            {
                "role": "user",
                "content": [
                    {"type": "text", "text": instruction},
                    {"type": "image_url", "image_url": {"url": data_url}},
                ],
            },
        ],
    }
    reply = llm_service.call_llm_raw(payload)
    text = llm_service.extract_text_from_response(reply)
    return _parse_vlm_point(text, w, h)


def spatial_salience_ground_point(
    image: Image.Image,
    prompt: str = "",
    spatial_description: str = "",
) -> Tuple[float, float]:
    """结合说明书空间先验词与图像梯度显著性定位最可能的控件中心点。"""
    w, h = image.size
    if w <= 2 or h <= 2:
        return float(w) * 0.5, float(h) * 0.5

    hint = f"{spatial_description} {prompt}".lower()
    x_min, x_max = 0.15, 0.85
    y_min, y_max = 0.15, 0.85

    if any(k in hint for k in ("顶", "上方", "上部", "上边", "top", "upper")):
        y_min, y_max = 0.10, 0.45
    elif any(k in hint for k in ("底", "下方", "下部", "下边", "bottom", "lower")):
        y_min, y_max = 0.55, 0.90

    if any(k in hint for k in ("右", "right")):
        x_min, x_max = 0.52, 0.90
    elif any(k in hint for k in ("左", "left")):
        x_min, x_max = 0.10, 0.48

    if any(k in hint for k in ("中央", "正中", "中间", "面板", "center", "middle", "panel")) and x_min == 0.15:
        x_min, x_max = 0.25, 0.75
    if any(k in hint for k in ("中央", "正中", "中间", "center", "middle")) and y_min == 0.15:
        y_min, y_max = 0.25, 0.75

    gray = np.asarray(image.convert("L"), dtype=np.float32)
    gx = np.abs(np.diff(gray, axis=1, prepend=gray[:, :1]))
    gy = np.abs(np.diff(gray, axis=0, prepend=gray[:1, :]))
    grad = gx + gy
    contrast = np.abs(gray - float(gray.mean()))
    energy = grad * 1.4 + contrast * 0.5

    ix1 = max(0, min(w - 1, int(round(x_min * w))))
    ix2 = max(ix1 + 1, min(w, int(round(x_max * w))))
    iy1 = max(0, min(h - 1, int(round(y_min * h))))
    iy2 = max(iy1 + 1, min(h, int(round(y_max * h))))

    roi = energy[iy1:iy2, ix1:ix2]
    if roi.size == 0 or float(roi.max()) <= 1e-3:
        return 0.5 * (ix1 + ix2), 0.5 * (iy1 + iy2)

    rh, rw = roi.shape
    grid_h = min(12, rh)
    grid_w = min(12, rw)
    best_score = -1.0
    best_x = 0.5 * (ix1 + ix2)
    best_y = 0.5 * (iy1 + iy2)
    for r in range(grid_h):
        r0 = (r * rh) // grid_h
        r1 = max(r0 + 1, ((r + 1) * rh) // grid_h)
        for c in range(grid_w):
            c0 = (c * rw) // grid_w
            c1 = max(c0 + 1, ((c + 1) * rw) // grid_w)
            score = float(roi[r0:r1, c0:c1].mean())
            if score > best_score:
                best_score = score
                best_x = float(ix1) + 0.5 * (c0 + c1)
                best_y = float(iy1) + 0.5 * (r0 + r1)

    return max(0.0, min(float(w - 1), best_x)), max(0.0, min(float(h - 1), best_y))


def ground_control_point(
    image: Image.Image,
    prompt: str,
    control: str = "",
    spatial_description: str = "",
) -> Tuple[float, float, str]:
    """混合指向定位：云端 VLM 优先 -> 可选本地 Molmo2 -> 空间先验显著性兜底。"""
    mode = os.environ.get("TECHROUTE_BACKEND_MODE")
    if mode == "full" and ENABLE_LOCAL_MOLMO:
        local_point = molmo_ground_point(image, prompt)
        if local_point is None:
            raise ValueError("本地视觉模型未找到目标控件。")
        return (*local_point, "local_molmo2")

    vlm_pt = cloud_vlm_ground_point(image, prompt, control=control, spatial_description=spatial_description)
    if vlm_pt is not None:
        return vlm_pt[0], vlm_pt[1], "cloud_vlm"
    if mode == "full":
        raise ValueError("视觉模型未找到目标控件。")

    if mode != "basic" and ENABLE_LOCAL_MOLMO:
        try:
            molmo_pt = molmo_ground_point(image, prompt)
            if molmo_pt is not None:
                return molmo_pt[0], molmo_pt[1], "local_molmo2"
        except Exception:
            pass

    px, py = spatial_salience_ground_point(image, prompt=prompt, spatial_description=spatial_description)
    return px, py, "spatial_salience"


def sam2_segment_with_point(
    image: Image.Image,
    point: Tuple[float, float],
    extra_points: Optional[List[Tuple[float, float]]] = None,
) -> Tuple[np.ndarray, float]:
    """使用本地 GPU SAM 2.1 执行单点或多点正向提示分割，返回二值 mask 与置信度。"""
    ensure_sam2_loaded()
    w, h = image.size
    pts: List[Tuple[float, float]] = [point]
    if extra_points:
        for p in extra_points[:9]:
            pts.append(p)
    clamped = [
        [
            max(0.0, min(float(max(0, w - 1)), float(px))),
            max(0.0, min(float(max(0, h - 1)), float(py))),
        ]
        for px, py in pts
    ]
    np_image = np.array(image.convert("RGB"))
    input_points = np.array(clamped, dtype=np.float32)
    input_labels = np.ones((len(clamped),), dtype=np.int32)
    with _sam2_lock, torch.inference_mode():
        sam2_image_predictor.set_image(np_image)
        masks, scores, _ = sam2_image_predictor.predict(
            point_coords=input_points,
            point_labels=input_labels,
            multimask_output=True,
        )
    best_idx = int(np.argmax(scores))
    best_mask = (masks[best_idx] > 0).astype(np.uint8)
    best_score = float(np.clip(scores[best_idx], 0.0, 1.0))
    return best_mask, best_score


def mask_center(mask: np.ndarray) -> Tuple[float, float]:
    ys, xs = np.where(mask > 0)
    if len(xs) == 0:
        return 0.0, 0.0
    return float(xs.mean()), float(ys.mean())


def extract_mask_geometry(mask: np.ndarray, fallback_point: Tuple[float, float]) -> Dict[str, object]:
    """提取分割掩码的中心点、外接框与 16 方向极角采样轮廓多边形（全部附带 [0,1] 归一化坐标）。"""
    h, w = mask.shape[:2]
    safe_w = float(max(1, w))
    safe_h = float(max(1, h))
    ys, xs = np.where(mask > 0)

    if len(xs) == 0:
        cx = max(0.0, min(safe_w - 1.0, float(fallback_point[0])))
        cy = max(0.0, min(safe_h - 1.0, float(fallback_point[1])))
        half_w = max(2.0, safe_w * 0.06)
        half_h = max(2.0, safe_h * 0.06)
        x1 = max(0.0, cx - half_w)
        x2 = min(safe_w, cx + half_w)
        y1 = max(0.0, cy - half_h)
        y2 = min(safe_h, cy + half_h)
        nx1, ny1, nx2, ny2 = x1 / safe_w, y1 / safe_h, x2 / safe_w, y2 / safe_h
        polygon = [
            [round(nx1, 4), round(ny1, 4)],
            [round(nx2, 4), round(ny1, 4)],
            [round(nx2, 4), round(ny2, 4)],
            [round(nx1, 4), round(ny2, 4)],
        ]
        return {
            "center_x": cx,
            "center_y": cy,
            "center_norm_x": cx / safe_w,
            "center_norm_y": cy / safe_h,
            "area_ratio": 0.0,
            "bbox_norm": [round(nx1, 4), round(ny1, 4), round(nx2, 4), round(ny2, 4)],
            "polygon_norm": polygon,
            "image_width": int(w),
            "image_height": int(h),
        }

    cx = float(xs.mean())
    cy = float(ys.mean())
    x1, x2 = float(xs.min()), float(xs.max() + 1)
    y1, y2 = float(ys.min()), float(ys.max() + 1)
    bbox_norm = [
        round(max(0.0, min(1.0, x1 / safe_w)), 4),
        round(max(0.0, min(1.0, y1 / safe_h)), 4),
        round(max(0.0, min(1.0, x2 / safe_w)), 4),
        round(max(0.0, min(1.0, y2 / safe_h)), 4),
    ]

    dx = xs.astype(np.float32) - cx
    dy = ys.astype(np.float32) - cy
    angles = np.arctan2(dy, dx)
    radii = np.hypot(dx, dy)

    num_bins = 16
    edges = np.linspace(-np.pi, np.pi, num_bins + 1)
    polygon_norm: List[List[float]] = []
    for k in range(num_bins):
        in_bin = (angles >= edges[k]) & (angles < edges[k + 1] if k < num_bins - 1 else angles <= edges[k + 1])
        if not np.any(in_bin):
            continue
        bin_radii = radii[in_bin]
        # 使用 92% 分位半径抑制孤立毛刺像素，保留真实轮廓边缘。
        target_r = float(np.percentile(bin_radii, 92))
        idx_local = int(np.argmin(np.abs(bin_radii - target_r)))
        px = float(xs[in_bin][idx_local])
        py = float(ys[in_bin][idx_local])
        polygon_norm.append([
            round(max(0.0, min(1.0, px / safe_w)), 4),
            round(max(0.0, min(1.0, py / safe_h)), 4),
        ])

    if len(polygon_norm) < 3:
        polygon_norm = [
            [bbox_norm[0], bbox_norm[1]],
            [bbox_norm[2], bbox_norm[1]],
            [bbox_norm[2], bbox_norm[3]],
            [bbox_norm[0], bbox_norm[3]],
        ]

    return {
        "center_x": cx,
        "center_y": cy,
        "center_norm_x": cx / safe_w,
        "center_norm_y": cy / safe_h,
        "area_ratio": float(len(xs)) / float(max(1, w * h)),
        "bbox_norm": bbox_norm,
        "polygon_norm": polygon_norm,
        "image_width": int(w),
        "image_height": int(h),
    }


def track_point_patch(
    prev_gray: Optional[np.ndarray],
    curr_gray: np.ndarray,
    prev_point: Tuple[float, float],
) -> Tuple[float, float]:
    """基于局部灰度块快速匹配的跨帧点传播，减少镜头小幅晃动导致的分割漂移。"""
    if prev_gray is None or prev_gray.shape != curr_gray.shape:
        return prev_point
    h, w = curr_gray.shape
    if h < 48 or w < 48:
        return prev_point

    px = int(round(max(12.0, min(float(w - 13), prev_point[0]))))
    py = int(round(max(12.0, min(float(h - 13), prev_point[1]))))
    half = 12
    template = prev_gray[py - half : py + half, px - half : px + half]
    if template.shape != (half * 2, half * 2):
        return prev_point

    t_centered = template - float(template.mean())
    if float(t_centered.std()) < 2.0:
        # 纹理过弱区域不做模板位移，直接沿用原锚点交由 SAM2 稳定传播。
        return prev_point

    search = 24
    best_score = float("inf")
    best_dx, best_dy = 0, 0
    for dy in range(-search, search + 1, 3):
        cy = py + dy
        if cy - half < 0 or cy + half > h:
            continue
        for dx in range(-search, search + 1, 3):
            cx = px + dx
            if cx - half < 0 or cx + half > w:
                continue
            cand = curr_gray[cy - half : cy + half, cx - half : cx + half]
            diff = np.abs((cand - float(cand.mean())) - t_centered).mean()
            if diff < best_score:
                best_score = float(diff)
                best_dx, best_dy = dx, dy

    fine_best_dx, fine_best_dy = best_dx, best_dy
    for dy in range(best_dy - 2, best_dy + 3):
        cy = py + dy
        if cy - half < 0 or cy + half > h:
            continue
        for dx in range(best_dx - 2, best_dx + 3):
            cx = px + dx
            if cx - half < 0 or cx + half > w:
                continue
            cand = curr_gray[cy - half : cy + half, cx - half : cx + half]
            diff = np.abs((cand - float(cand.mean())) - t_centered).mean()
            if diff < best_score:
                best_score = float(diff)
                fine_best_dx, fine_best_dy = dx, dy

    new_x = max(0.0, min(float(w - 1), prev_point[0] + float(fine_best_dx)))
    new_y = max(0.0, min(float(h - 1), prev_point[1] + float(fine_best_dy)))
    return new_x, new_y
