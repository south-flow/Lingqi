"""存储工具：路径常量、JSON 持久化、图片与 base64 转换。"""

import base64
import io
import json
import os
import tempfile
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
    # Readers must see either the previous or the complete new document, never
    # a half-written JSON file while background ingest/build tasks are running.
    path.parent.mkdir(parents=True, exist_ok=True)
    content = json.dumps(obj, ensure_ascii=False, indent=2, allow_nan=False)
    tmp_path = None
    try:
        with tempfile.NamedTemporaryFile(mode="w", encoding="utf-8", dir=path.parent, suffix=".tmp", delete=False) as handle:
            tmp_path = Path(handle.name)
            handle.write(content)
            handle.flush()
            os.fsync(handle.fileno())
        os.replace(tmp_path, path)
    finally:
        if tmp_path is not None:
            tmp_path.unlink(missing_ok=True)


def load_json(path: Path) -> Optional[dict]:
    if not path.exists():
        return None
    try:
        value = json.loads(path.read_text(encoding="utf-8"))
        return value if isinstance(value, dict) else None
    except Exception:
        return None


def decode_b64_to_pil(image_b64: str) -> Image.Image:
    # 将前端上传的 base64 图像解码为 RGB 图片。
    try:
        encoded = image_b64.strip()
        if encoded.startswith("data:"):
            header, encoded = encoded.split(",", 1)
            if not header.startswith("data:image/") or ";base64" not in header:
                raise ValueError("Expected a base64 image data URL")
        # Bound both compressed input and decoded dimensions.
        if len(encoded) > 28_000_000:
            raise ValueError("Image payload exceeds 20 MB")
        raw = base64.b64decode("".join(encoded.split()), validate=True)
        with Image.open(io.BytesIO(raw)) as source:
            if source.width * source.height > 25_000_000:
                raise ValueError("Image exceeds 25 megapixels")
            return source.convert("RGB")
    except (ValueError, OSError, Image.DecompressionBombError) as exc:
        raise ValueError("Invalid or oversized base64 image") from exc


def encode_pil_to_b64(image: Image.Image, fmt: str = "PNG") -> str:
    buf = io.BytesIO()
    image.save(buf, format=fmt)
    return base64.b64encode(buf.getvalue()).decode("ascii")
