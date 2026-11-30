"""Verify full startup and camera reconstruction without a real cloud account."""

import base64
import io
import json
import os
import random
import socket
import subprocess
import sys
import tempfile
import threading
import time
import urllib.error
import urllib.request
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

import numpy as np
from PIL import Image, ImageDraw


def sample_views() -> list[str]:
    """Project three textured surfaces at different depths across a virtual camera sweep."""
    rng = random.Random(12)
    textures = []
    for bounds in [(-3.5, -2.7, 3.5, 2.7, 6.7), (-1.6, -1.1, 0.0, 0.9, 4.2), (0.15, -0.8, 1.4, 0.7, 5.1)]:
        tile = Image.new("RGB", (720, 560), "#cacaca")
        draw = ImageDraw.Draw(tile)
        for i in range(1400):
            x, y = rng.randrange(710), rng.randrange(550)
            radius = rng.randrange(3, 20)
            col = tuple(rng.randrange(25, 240) for _ in range(3))
            shape = draw.ellipse if i % 3 else draw.rectangle
            shape((x, y, x + radius, y + radius), fill=col)
        textures.append((bounds, tile))

    frames = []
    width, height = 640, 480
    for offset in np.linspace(-1.65, 1.65, 13):
        center = np.array([offset, 0.14 * np.cos(offset * 1.2), 0.1 * offset**2])
        forward = np.array([0, 0, 5.7]) - center
        forward /= np.linalg.norm(forward)
        right = np.cross([0, 1, 0], forward)
        right /= np.linalg.norm(right)
        down = np.cross(forward, right)
        rotation = np.stack([right, down, forward])
        frame = Image.new("RGB", (width, height), "#333333")
        for (x0, y0, x1, y1, z), tile in textures:
            corners = [(x0, y0, z), (x1, y0, z), (x1, y1, z), (x0, y1, z)]
            destination = []
            for corner in corners:
                x, y, depth = rotation @ (np.array(corner) - center)
                destination.append((610 * x / depth + width / 2, 610 * y / depth + height / 2))
            rows, values = [], []
            for (x, y), (u, v) in zip(destination, [(0, 0), (tile.width, 0), tile.size, (0, tile.height)]):
                rows.extend([[x, y, 1, 0, 0, 0, -u * x, -u * y], [0, 0, 0, x, y, 1, -v * x, -v * y]])
                values.extend([u, v])
            warp = tile.convert("RGBA").transform(frame.size, Image.Transform.PERSPECTIVE, np.linalg.solve(rows, values), Image.Resampling.BILINEAR)
            frame.paste(warp, mask=warp.getchannel("A"))
        out = io.BytesIO()
        frame.save(out, "JPEG", quality=88)
        frames.append("data:image/jpeg;base64," + base64.b64encode(out.getvalue()).decode("ascii"))
    return frames


class LocalModelHandler(BaseHTTPRequestHandler):
    def do_POST(self):
        payload = json.loads(self.rfile.read(int(self.headers["Content-Length"])))
        messages = payload["messages"]
        content = messages[-1]["content"]
        if not any(isinstance(item, dict) and item.get("type") == "image_url" for item in content):
            self.send_error(400)
            return
        system = messages[0]["content"]
        if "定位" in system:
            response = {"point_norm": [0.5, 0.5]}
        else:
            response = {"device_name": "Synthetic device", "controls": [{"control": "POWER", "steps": ["Press POWER"]}]}
        body = json.dumps({"choices": [{"message": {"content": json.dumps(response)}}]}).encode()
        self.send_response(200)
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        self.wfile.write(body)

    def log_message(self, *_):
        pass


def request(base: str, path: str, payload=None, expected=200) -> dict:
    body = json.dumps(payload).encode() if payload is not None else None
    req = urllib.request.Request(base + path, data=body, headers={"Content-Type": "application/json"})
    try:
        response = urllib.request.build_opener(urllib.request.ProxyHandler({})).open(req, timeout=8)
    except urllib.error.HTTPError as error:
        response = error
    with response:
        assert response.status == expected, (path, response.status)
        return json.load(response).get("data", {})


def wait_task(base: str, task_id: str) -> dict:
    for _ in range(180):
        task = request(base, f"/v2/tasks/{task_id}")
        if task["status"] in {"succeeded", "failed"}:
            return task
        time.sleep(1)
    raise TimeoutError("Backend task did not finish")


def main():
    with tempfile.TemporaryDirectory(prefix="techroute-full-test-") as data_dir, ThreadingHTTPServer(("127.0.0.1", 0), LocalModelHandler) as model:
        model_thread = threading.Thread(target=model.serve_forever, daemon=True)
        model_thread.start()
        with socket.socket() as port_socket:
            port_socket.bind(("127.0.0.1", 0))
            port = port_socket.getsockname()[1]
        environment = dict(
            os.environ,
            TECHROUTE_DATA_DIR=data_dir,
            TECHROUTE_LLM_ENDPOINT=f"http://127.0.0.1:{model.server_port}/v1/chat/completions",
            TECHROUTE_LLM_API_KEY="local-test-provider",
            TECHROUTE_ENABLE_LOCAL_MOLMO="0",
            TECHROUTE_DISABLE_MODEL_LOAD="0",
        )
        command = [sys.executable, "-X", "utf8", "-m", "techroute_backend.launch_windows", "--no-gui", "--port", str(port)]
        with subprocess.Popen(command, env=environment) as server:
            try:
                base = f"http://127.0.0.1:{port}"
                for _ in range(90):
                    if server.poll() is not None:
                        raise RuntimeError(f"Full startup exited with {server.returncode}")
                    try:
                        health = request(base, "/healthy")
                        break
                    except OSError:
                        time.sleep(1)
                else:
                    raise TimeoutError("Full startup did not become ready")
                assert health["mode"] == "full" and health["models"]["sam2_loaded"]
                assert health["geometry_source"] == "colmap_sparse"
                request(base, "/v2/config/runtime", {}, expected=403)

                frames = sample_views()
                manual_id = request(base, "/v2/manual/ingest", {"image_data_urls": [frames[0]], "max_pages": 1})["task_id"]
                manual = wait_task(base, manual_id)
                assert manual["result"]["knowledge"]["controls"][0]["control"] == "POWER"
                bad_id = request(base, "/v2/reconstruction/jobs", {"device_id": "sample", "frame_data_urls": frames[:1]})["task_id"]
                assert wait_task(base, bad_id)["status"] == "failed"
                request(base, f"/v2/reconstruction/{bad_id}/mesh", expected=404)

                recon_id = request(base, "/v2/reconstruction/jobs", {"device_id": "sample", "frame_data_urls": frames})["task_id"]
                task = wait_task(base, recon_id)
                assert task["status"] == "succeeded", task.get("error")
                assert task["result"]["anchor_localization"] is True
                mesh = request(base, f"/v2/reconstruction/{recon_id}/mesh")["mesh_data"]
                assert mesh["geometry_source"] == "colmap_sparse" and len(mesh["point_cloud"]) >= 16
                views = request(base, f"/v2/reconstruction/{recon_id}/render_views", {"views": []})["views"]
                assert len(views) >= 3 and all(len(view["projection_matrix"]) == 3 for view in views)
                print(f"Full mode checks passed: CUDA/SAM startup, local test gateway, {len(mesh['point_cloud'])} COLMAP points and {len(views)} calibrated views.")
            finally:
                server.terminate()
                server.wait(timeout=10)
                model.shutdown()
                model_thread.join()


if __name__ == "__main__":
    main()
