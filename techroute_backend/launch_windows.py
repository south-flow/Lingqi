"""Start the backend in the same process that verified and loaded its models."""

from __future__ import annotations

import argparse
import ctypes
import os
import socket
import sys
from pathlib import Path


def check_dependencies() -> list[str]:
    if sys.version_info < (3, 11):
        return ["当前 Python 版本低于 3.11。请设置 TECHROUTE_PYTHON 指向 Python 3.11 的 python.exe。"]
    try:
        # Initialize the native inference runtime before the web stack. This
        # order is also used by the real reconstruction acceptance runner.
        import torch  # noqa: F401
        import fastapi  # noqa: F401
        import uvicorn  # noqa: F401
        from .services import model_runtime  # noqa: F401
    except (ImportError, OSError):
        return ["Python 依赖缺失或无法加载。运行 python -m pip install -r techroute_backend/requirements.txt。"]
    return []


def check_port(port: int) -> list[str]:
    with socket.socket() as sock:
        if hasattr(socket, "SO_EXCLUSIVEADDRUSE"):
            sock.setsockopt(socket.SOL_SOCKET, socket.SO_EXCLUSIVEADDRUSE, 1)
        try:
            sock.bind(("127.0.0.1", port))
        except OSError:
            return [f"127.0.0.1:{port} 已占用。可用 Start-Backend.cmd --port 8001 启动，并同步修改 USB 转发端口。"]
    return []


def full_preflight(check_only: bool) -> list[str]:
    from PIL import Image, ImageDraw

    from .schemas import ManualIngestRequest
    from .services import llm, model_runtime, reconstruction_engine

    issues = []
    if model_runtime.DISABLE_MODEL_LOAD:
        issues.append("模型加载被禁用。请移除 TECHROUTE_DISABLE_MODEL_LOAD 设置。")
    status = model_runtime.get_runtime_status()
    if not status["sam2_ckpt_exists"]:
        issues.append(
            f"缺少 SAM 2.1 权重：{Path(model_runtime.sam2_ckpt)}\n"
            "在 github.com/facebookresearch/sam2 的 Download Checkpoints 下载对应权重，放到上述位置。"
        )
    if model_runtime.build_sam2 is None:
        issues.append("无法导入 SAM 2.1。请检查 sam2-main 和 requirements.txt 中的 PyTorch、torchvision、hydra-core。")
    if not llm.is_configured():
        issues.append("图片说明书解析需要视觉模型。复制 techroute_backend/.env.example 为同目录的 .env，并配置 TECHROUTE_LLM_API_KEY。")
    if model_runtime.ENABLE_LOCAL_MOLMO:
        try:
            model_runtime.check_local_molmo_files()
        except (OSError, ValueError, KeyError, TypeError):
            issues.append("本地 MolmoPoint 权重不可用。按 README 下载完整模型，把 MOLMO_HF_MODEL 指向本地目录。")
    try:
        reconstruction_engine.load_tool()
    except (ImportError, OSError, RuntimeError):
        issues.append("缺少 3D 重建工具 PyCOLMAP。运行 python -m pip install -r techroute_backend/requirements-full.txt。")
    if check_only or issues:
        return issues

    image = Image.new("RGB", (224, 144), "#eeeeee")
    draw = ImageDraw.Draw(image)
    draw.rectangle((76, 36, 148, 105), fill="#a11d25")
    draw.text((92, 64), "POWER", fill="white")
    print(f"正在用 {model_runtime.device} 预加载并验证 SAM 2.1…", flush=True)
    try:
        mask, _ = model_runtime.sam2_segment_with_point(image, (112, 72))
        if not mask.any():
            raise ValueError("empty mask")
    except Exception as error:
        issues.append(f"SAM 2.1 分割自检失败（{type(error).__name__}）。请核对检查点、PyTorch 和可用内存。")

    print("正在用合成示例图验证视觉模型…", flush=True)
    from .routers.manual import build_manual_knowledge

    try:
        manual = build_manual_knowledge(ManualIngestRequest(
            display_name="Startup sample power button guide",
            image_data_urls=[model_runtime.encode_pil_jpeg_data_url(image)],
            max_pages=1,
        ))
        names = [entry["control"].casefold() for entry in manual["controls"]]
        if manual.get("fallback_mode") or not any(alias in name for name in names for alias in ("power", "电源", "开关", "开机")):
            raise ValueError("Expected a power control")
    except (ValueError, KeyError, TypeError):
        issues.append("视觉模型未能解析示例图里的电源键。请核对 API Key、模型权限、网络和网关地址。")
    try:
        if model_runtime.ENABLE_LOCAL_MOLMO:
            point = model_runtime.molmo_ground_point(image, "Point to the red power button.")
        else:
            point = model_runtime.cloud_vlm_ground_point(image, "Point to the red power button.")
        if not point or not (76 <= point[0] <= 148 and 36 <= point[1] <= 105):
            issues.append("控件定位自检失败。请检查视觉模型能否返回有效的图像坐标。")
    except Exception as error:
        issues.append(f"控件定位模型运行失败（{type(error).__name__}）。请核对模型和推理环境。")
    return issues


def choose_action(issues: list[str], no_gui: bool, can_use_basic: bool) -> str:
    details = "\n\n".join(issues)
    print(details, file=sys.stderr, flush=True)
    if no_gui or sys.platform != "win32":
        return "exit"

    dialog = ctypes.windll.user32.MessageBoxW
    if can_use_basic:
        footer = "重试：补齐后重新检查。\n忽略：启动基础模式。\n中止：退出。"
        response = dialog(None, f"{details}\n\n{footer}", "灵启解物 · 完整后端未就绪", 0x0002 | 0x0030 | 0x0100)
        return {4: "retry", 5: "basic"}.get(response, "exit")
    dialog(None, details, "灵启解物 · 后端无法启动", 0x0010)
    return "exit"


def main() -> int:
    os.environ.setdefault("TECHROUTE_REQUIRE_USER_AUTH", "1")
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--mode", choices=("full", "basic", "api"), default="full")
    parser.add_argument("--lan", action="store_true", help="listen on the local network; use only on a trusted private network")
    parser.add_argument("--port", type=int, default=8000, metavar="PORT")
    parser.add_argument("--check", action="store_true", help="check local prerequisites without starting or calling a model")
    parser.add_argument("--no-gui", action="store_true", help="report failures in the console and exit")
    args = parser.parse_args()
    if not 1 <= args.port <= 65535:
        parser.error("--port must be between 1 and 65535")
    mode = args.mode
    no_gui = args.no_gui or args.check

    issues = check_dependencies()
    if issues:
        choose_action(issues, no_gui, can_use_basic=False)
        return 2
    if not args.check:
        issues = check_port(args.port)
        if issues:
            if mode == "full":
                issues.extend(full_preflight(check_only=True))
            choose_action(issues, no_gui, can_use_basic=False)
            return 2

    if mode == "full":
        issues = full_preflight(args.check)
        if issues:
            action = choose_action(issues, no_gui, can_use_basic=True)
            if action == "retry":
                return 10  # Restart the Python process so repaired dependencies and .env are reloaded.
            if action != "basic":
                return 2
            mode = "basic"
    if args.check:
        print("本机启动条件检查通过。", flush=True)
        return 0

    os.environ["TECHROUTE_BACKEND_MODE"] = mode
    os.environ["TECHROUTE_LOOPBACK_ONLY"] = "0" if args.lan else "1"
    if mode == "basic":
        from .services import llm

        llm.llm_api_key = ""
    import uvicorn

    from .server import app

    print(f"后端模式：{mode}。Android USB 地址：http://127.0.0.1:{args.port}", flush=True)
    uvicorn.run(app, host="0.0.0.0" if args.lan else "127.0.0.1", port=args.port, proxy_headers=False)
    return 0


if __name__ == "__main__":
    sys.exit(main())
