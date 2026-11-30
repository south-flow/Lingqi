"""存储工具：路径常量、JSON 持久化、图片与 base64 转换。"""

import base64
import io
import json
import os
from pathlib import Path
from typing import Optional

from PIL import Image

PROJECT_ROOT = Path(__file__).resolve().parent.parent.parent
DATA_ROOT = Path(os.environ["TECHROUTE_DATA_DIR"]).resolve() if os.environ.get("TECHROUTE_DATA_DIR") else (PROJECT_ROOT / "techroute_data")
MANUAL_DIR = DATA_ROOT / "manuals"
RECON_DIR = DATA_ROOT / "reconstruction"
ANCHOR_DIR = DATA_ROOT / "anchors"
QA_DIR = DATA_ROOT / "qa_index"

for d in (DATA_ROOT, MANUAL_DIR, RECON_DIR, ANCHOR_DIR, QA_DIR):
    # 启动时确保目录存在，避免后续写文件时报错。
    d.mkdir(parents=True, exist_ok=True)


def path_within(root: Path, path: Path) -> Optional[Path]:
    try:
        resolved = path.resolve()
        return resolved if resolved.is_relative_to(root.resolve()) else None
    except (OSError, ValueError):
        return None


def record_path(root: Path, record_id: str, extension: str = "") -> Optional[Path]:
    if not record_id or record_id in {".", ".."} or any(c in record_id for c in '/\\:<>"|?*'):
        return None
    return path_within(root, root / f"{record_id}{extension}")


def save_json(path: Path, obj: dict) -> None:
    # 统一 JSON 输出格式，便于排查与回放。
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(obj, ensure_ascii=False, indent=2), encoding="utf-8")


def load_json(path: Path) -> Optional[dict]:
    if not path.exists():
        return None
    try:
        return json.loads(path.read_text(encoding="utf-8"))
    except Exception:
        return None


def decode_b64_to_pil(image_b64: str) -> Image.Image:
    # 将前端上传的 base64 图像解码为 RGB 图片。
    raw = base64.b64decode(image_b64)
    return Image.open(io.BytesIO(raw)).convert("RGB")


def encode_pil_to_b64(image: Image.Image, fmt: str = "PNG") -> str:
    buf = io.BytesIO()
    image.save(buf, format=fmt)
    return base64.b64encode(buf.getvalue()).decode("ascii")
