"""运行态自检脚本：HTTP 核心接口 + WebSocket 一次握手与最小帧验证。"""

import argparse
import asyncio
import base64
import json
import time
import urllib.error
import urllib.request


def tiny_png_b64() -> str:
    # 1x1 PNG（白色像素）
    raw = base64.b64decode(
        "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO6p4lYAAAAASUVORK5CYII="
    )
    return base64.b64encode(raw).decode("ascii")


def request_json(base_url: str, method: str, path: str, body=None, timeout=20):
    url = f"{base_url.rstrip('/')}{path}"
    data = None
    headers = {"Content-Type": "application/json"}
    if body is not None:
        data = json.dumps(body).encode("utf-8")
    req = urllib.request.Request(url, data=data, headers=headers, method=method)
    opener = urllib.request.build_opener(urllib.request.ProxyHandler({}))
    try:
        with opener.open(req, timeout=timeout) as resp:
            text = resp.read().decode("utf-8", errors="ignore")
            return resp.status, json.loads(text) if text else {}
    except urllib.error.HTTPError as e:
        text = e.read().decode("utf-8", errors="ignore")
        try:
            payload = json.loads(text) if text else {}
        except Exception:
            payload = {"raw": text}
        return e.code, payload


def unwrap_data(payload: dict) -> dict:
    if isinstance(payload, dict) and payload.get("success") is True and isinstance(payload.get("data"), dict):
        return payload["data"]
    return {}


def task_status(payload: dict) -> str:
    data = unwrap_data(payload)
    return data.get("status") or data.get("state") or ""


def wait_for_task(base: str, path: str, timeout: float = 10) -> tuple[int, dict]:
    deadline = time.monotonic() + timeout
    while True:
        code, payload = request_json(base, "GET", path)
        if code != 200 or task_status(payload) in {"succeeded", "done", "failed", "error"}:
            return code, payload
        if time.monotonic() >= deadline:
            return code, payload
        time.sleep(0.15)


def synthetic_button_png_b64() -> str:
    """生成 128x128 合成测试图，用于验证 SAM 2.1 GPU 分割与多边形轮廓提取。"""
    import io
    from PIL import Image, ImageDraw

    img = Image.new("RGB", (128, 128), (225, 228, 232))
    draw = ImageDraw.Draw(img)
    draw.rectangle([42, 42, 86, 86], fill=(34, 139, 34), outline=(15, 23, 42), width=3)
    buf = io.BytesIO()
    img.save(buf, format="PNG")
    return base64.b64encode(buf.getvalue()).decode("ascii")


async def ws_smoke(base_ws_url: str, protocol_only: bool = False, frame_timeout: float = 30.0):
    try:
        import websockets  # type: ignore
    except ImportError:
        return "SKIP", "未安装 websockets，跳过 WS 自检"

    # 1) 创建 tracking session
    status, payload = request_json(
        base_ws_url.replace("ws://", "http://").replace("wss://", "https://"),
        "POST",
        "/v1/tracking/sam2/start",
        {
            "pipeline": "cloud_vlm+sam2.1",
            "device_name": "smoke_device",
            "control": "开始按键",
            "spatial_description": "机器面板正中位置",
            "anchor_ref": "anchor_1",
            "task_repr": {"steps": ["步骤1：轻触开始按键启动工作"]},
        },
    )
    start_data = unwrap_data(payload)
    if status >= 400 or "session_id" not in start_data:
        return "FAIL", f"start_tracking失败: {status} {payload}"

    session_id = start_data["session_id"]
    ws_url = f"{base_ws_url.rstrip('/')}/ws/tracking/{session_id}"
    test_img_b64 = synthetic_button_png_b64()
    try:
        async with websockets.connect(ws_url, open_timeout=8, close_timeout=3) as ws:
            first = await asyncio.wait_for(ws.recv(), timeout=8)
            if json.loads(first).get("type") != "status":
                return "FAIL", "WS 未确认追踪会话已就绪"
            msg = {
                "type": "frame",
                "frame_id": 1,
                "image_b64": test_img_b64,
            }
            await ws.send(json.dumps(msg))
            second = await asyncio.wait_for(ws.recv(), timeout=frame_timeout)
            data = json.loads(second)
            if data.get("type") != "tracking_result" or data.get("frame_id") != 1:
                return "FAIL", f"WS返回异常类型: {data}"
            conf = float(data.get("confidence", 0.0))
            bbox = data.get("bbox_norm") or []
            poly = data.get("polygon_norm") or []
            if not protocol_only and (conf <= 0.0 or len(bbox) != 4 or len(poly) < 3):
                return "FAIL", f"SAM2 分割未返回有效几何: conf={conf}, bbox={bbox}, poly_len={len(poly)}, err={data.get('error')}"
            if protocol_only and conf <= 0 and (bbox or poly or not data.get("error")):
                return "FAIL", "不可用模型必须返回明确错误且不能伪造几何"
            # 切换目标控件并验证第二帧传播
            await ws.send(json.dumps({"type": "switch_control", "control": "取消按键", "spatial_description": "面板右侧"}))
            switched = json.loads(await asyncio.wait_for(ws.recv(), timeout=8))
            if switched.get("type") != "status":
                return "FAIL", f"WS 未确认已切换控件: {switched}"
            await ws.send(json.dumps({"type": "frame", "frame_id": 2, "image_b64": test_img_b64}))
            third = json.loads(await asyncio.wait_for(ws.recv(), timeout=frame_timeout))
            if (
                third.get("type") != "tracking_result"
                or third.get("frame_id") != 2
                or third.get("control") != "取消按键"
                or (not protocol_only and float(third.get("confidence", 0.0)) <= 0.0)
            ):
                return "FAIL", f"切换控件后帧返回异常: {third}"
            if protocol_only:
                return "PASS", "WS握手、帧协议、切换目标成功（未验证模型分割精度）"
            return "PASS", (
                f"WS+SAM2.1连通成功: conf={conf:.3f}, src={data.get('grounding_source')}, "
                f"poly={len(poly)}点, device={start_data.get('device')}"
            )
    except Exception as e:
        return "FAIL", f"WS连接或收发失败: {e}"


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--base-url", default="http://127.0.0.1:8000", help="后端HTTP地址")
    parser.add_argument("--in-process", action="store_true", help="临时启动本地 uvicorn 做隔离自检")
    parser.add_argument("--protocol-only", action="store_true", help="仅检查WS协议与模型不可用时的降级，不能视为SAM2验收")
    parser.add_argument("--frame-timeout", type=float, default=30.0, help="单帧等待秒数；CPU大模型冷启动可设置120")
    args = parser.parse_args()

    srv = None
    tmp_dir = None
    if args.in_process:
        import os
        import shutil
        import sys
        import socket
        import tempfile
        import threading
        import uvicorn
        from pathlib import Path

        root_dir = str(Path(__file__).resolve().parent.parent)
        if root_dir not in sys.path:
            sys.path.insert(0, root_dir)
        tmp_dir = tempfile.mkdtemp(prefix="techroute_smoke_")
        os.environ["TECHROUTE_DATA_DIR"] = tmp_dir
        sock = socket.socket()
        sock.bind(("127.0.0.1", 0))
        port = sock.getsockname()[1]
        sock.close()
        base = f"http://127.0.0.1:{port}"
        from techroute_backend.server import create_app

        config = uvicorn.Config(create_app(), host="127.0.0.1", port=port, log_level="warning")
        srv = uvicorn.Server(config)
        t = threading.Thread(target=srv.run, daemon=True)
        t.start()
        for _ in range(40):
            try:
                st_tmp, _ = request_json(base, "GET", "/healthy", timeout=1)
                if st_tmp == 200:
                    break
            except Exception:
                time.sleep(0.15)
    else:
        base = args.base_url.rstrip("/")

    ws_base = ("wss://" if base.startswith("https://") else "ws://") + base.split("://", 1)[1]

    checks = []

    def record_check(name, code, payload, valid=True):
        checks.append((name, code, payload, code == 200 and bool(unwrap_data(payload)) and valid))

    # 1) healthy & health & config
    record_check("GET /healthy", *request_json(base, "GET", "/healthy"))
    record_check("GET /health", *request_json(base, "GET", "/health"))
    record_check("GET /v2/config/runtime", *request_json(base, "GET", "/v2/config/runtime"))

    # 2) manual analyze
    record_check(
        "POST /v1/manual/structured/analyze",
        *request_json(
            base,
            "POST",
            "/v1/manual/structured/analyze",
            {
                "mime_type": "text/plain",
                "display_name": "smoke",
                "pdf_text": "设备有电源键和模式键。步骤: 先开机再切模式。",
            },
        )
    )

    # 3) manual ingest + status + knowledge + rag/query + lookup_barcode
    st, pl = request_json(
        base,
        "POST",
        "/v2/manual/ingest",
        {
            "display_name": "九阳智能电饭煲",
            "mime_type": "text/plain",
            "pdf_text": "电源键用于开关机。\n\n预约定时键用于设置定时煮饭时间，夏季预约不宜超过8小时。",
            "use_llm": False,
            "barcode": "6922266400018",
            "max_pages": 2,
        },
    )
    ingest_data = unwrap_data(pl)
    manual_id = ingest_data.get("manual_id")
    task_id = ingest_data.get("task_id")
    record_check("POST /v2/manual/ingest", st, pl, bool(task_id and manual_id))
    if st == 200 and task_id and manual_id:
        s2, p2 = wait_for_task(base, f"/v2/manual/ingest/{task_id}")
        ready = task_status(p2) in {"succeeded", "done"}
        record_check("GET /v2/manual/ingest/{task_id}", s2, p2, ready)
        if ready:
            s3, p3 = request_json(base, "GET", f"/v2/manual/knowledge/{manual_id}")
            record_check("GET /v2/manual/knowledge/{manual_id}", s3, p3, bool(unwrap_data(p3).get("knowledge")))
            s_rag, p_rag = request_json(
                base,
                "POST",
                "/v2/manual/rag/query",
                {"manual_id": manual_id, "query": "怎么用预约定时功能煮饭？", "top_k": 3},
            )
            record_check("POST /v2/manual/rag/query", s_rag, p_rag, bool(unwrap_data(p_rag).get("answer")))

    s_bar, p_bar = request_json(
        base,
        "POST",
        "/v2/manual/lookup_barcode",
        {"raw_value": "6922266400018"},
    )
    record_check("POST /v2/manual/lookup_barcode", s_bar, p_bar, bool(unwrap_data(p_bar).get("knowledge")))

    # 4) reconstruction create + status + mesh + render_views
    st, pl = request_json(
        base,
        "POST",
        "/v2/reconstruction/jobs",
        {"device_id": "九阳电饭煲_JYF-40FS69", "frame_data_urls": [f"data:image/png;base64,{tiny_png_b64()}"], "target_controls": 3, "use_real_pipeline": False},
    )
    recon_id = unwrap_data(pl).get("task_id")
    record_check("POST /v2/reconstruction/jobs", st, pl, bool(recon_id))
    if st == 200 and recon_id:
        s2, p2 = wait_for_task(base, f"/v2/reconstruction/jobs/{recon_id}")
        ready = task_status(p2) in {"succeeded", "done"}
        record_check("GET /v2/reconstruction/jobs/{task_id}", s2, p2, ready)
        if ready:
            s_mesh, p_mesh = request_json(base, "GET", f"/v2/reconstruction/{recon_id}/mesh")
            record_check("GET /v2/reconstruction/{id}/mesh", s_mesh, p_mesh, bool(unwrap_data(p_mesh).get("mesh_data")))
            s3, p3 = request_json(base, "POST", f"/v2/reconstruction/{recon_id}/render_views", {"views": ["view_0"]})
            views = unwrap_data(p3).get("views")
            has_view = isinstance(views, list) and any(
                isinstance(view, dict) and view.get("view_id") == "view_0" and view.get("image_b64") for view in views
            )
            record_check("POST /v2/reconstruction/{id}/render_views", s3, p3, has_view)

    # 5) localization
    s4, p4 = request_json(base, "POST", "/v2/localization/molmo2/point", {"view_id": "view_0", "image_b64": tiny_png_b64(), "prompt": "point to power button"})
    record_check("POST /v2/localization/molmo2/point", s4, p4, task_status(p4) == "ok")
    # Known 3D target (0, 0, 5), three distinct calibrated cameras. Empty
    # observations are not evidence of a successful localization.
    samples = [{"view_id": f"view_{index}", "x": 64 - 20 * origin, "y": 64, "confidence": 0.95,
                "projection_matrix": [[100, 0, 64, -100 * origin], [0, 100, 64, 0], [0, 0, 1, 0]]}
               for index, origin in enumerate((-1, 0, 1))]
    s5, p5 = request_json(base, "POST", "/v2/localization/anchors/build", {"device_id": "smoke_device", "controls": [{"control": "power", "anchor_ref": "power"}], "observations": {"power": samples}, "auto_observe": False, "min_views": 3})
    record_check("POST /v2/localization/anchors/build", s5, p5, unwrap_data(p5).get("anchor_count") == 1)
    s6, p6 = request_json(base, "GET", "/v2/localization/anchors/smoke_device")
    record_check("GET /v2/localization/anchors/{device_id}", s6, p6, unwrap_data(p6).get("found") is True)
    s7, p7 = request_json(
        base,
        "POST",
        "/v2/qa/region",
        {"manual_id": manual_id or "not-exist", "question": "预约定时怎么用", "image_b64": tiny_png_b64(), "bbox": [0, 0, 1, 1], "top_k": 3},
    )
    record_check("POST /v2/qa/region", s7, p7, bool(unwrap_data(p7).get("answer")))

    # 6) websocket smoke
    ws_status, ws_msg = asyncio.run(ws_smoke(ws_base, protocol_only=args.protocol_only, frame_timeout=args.frame_timeout))

    if srv is not None:
        srv.should_exit = True
    if tmp_dir:
        time.sleep(0.2)
        shutil.rmtree(tmp_dir, ignore_errors=True)

    print("\n=== HTTP Smoke Checks ===")
    ok = 0
    for name, code, payload, good in checks:
        ok += 1 if good else 0
        print(f"[{'PASS' if good else 'FAIL'}] {name} -> {code}")
        if not good:
            print("  ", str(payload)[:500])

    print("\n=== WS Smoke Check ===")
    print(f"[{ws_status}] {ws_msg}")

    skipped = int(ws_status == "SKIP")
    total = len(checks) + 1 - skipped
    passed = ok + int(ws_status == "PASS")
    print(f"\nSummary: {passed}/{total} checks passed, {skipped} skipped.")
    if passed != total:
        raise SystemExit(1)


if __name__ == "__main__":
    main()
