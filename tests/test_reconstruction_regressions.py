"""Exercise persisted reconstruction assets and camera coordinate conversion."""
import tempfile
from pathlib import Path
from unittest.mock import patch

from fastapi.testclient import TestClient
from PIL import Image

from techroute_backend.server import app
from techroute_backend.routers import reconstruction as route
from techroute_backend.services import state, storage


def test_legacy_template_generates_downloadable_assets():
    with tempfile.TemporaryDirectory() as tmp, patch.object(storage, "RECON_DIR", Path(tmp)), patch.object(state, "TASK_DB_PATH", Path(tmp) / "tasks.db"):
        state.init_task_store()
        with TestClient(app) as client:
            response = client.post("/v1/reconstruction/instantsplat/build", json={"pipeline": "legacy", "manual_imported": True, "target_controls": 3})
            assert response.status_code == 200
            data = response.json()["data"]
            assert data["geometry_source"] == "template"
            assert data["gaussian_count"] == 0
            ply = client.get(data["model_url"])
            assert ply.status_code == 200 and ply.content.splitlines()[0] == b"ply"
            assert f'element vertex {data["point_cloud_count"]}'.encode() in ply.content
            png = client.get(data["preview_image_url"])
            assert png.status_code == 200 and png.content.startswith(b"\x89PNG")


def test_artifact_does_not_serve_files_outside_reconstruction_root():
    task = {"status": "succeeded", "result": {"model_path": __file__}}
    with patch.object(state, "get_task_by_type", return_value=task), TestClient(app) as client:
        assert client.get("/v2/reconstruction/example/artifacts/model").status_code == 404


def test_render_uses_calibrated_camera_dimensions():
    with tempfile.TemporaryDirectory() as tmp, patch.object(storage, "RECON_DIR", Path(tmp)):
        frame = Path(tmp) / "capture.jpg"
        Image.new("RGB", (100, 50)).save(frame)
        task = {"request": {"device_id": "test"}, "result": {"geometry_source": "colmap_sparse", "frame_paths": [str(frame)]}}
        pose = {"view_id": "view_0", "image_width": 200, "image_height": 100, "projection_matrix": [[200, 0, 100, 0], [0, 200, 50, 0], [0, 0, 1, 0]]}
        with patch.object(state, "get_task_by_type", return_value=task), patch.object(route, "load_pose_views", return_value=[pose]), TestClient(app) as client:
            data = client.post("/v2/reconstruction/test/render_views", json={"views": ["view_0"]}).json()["data"]["views"][0]
            assert (data["image_width"], data["image_height"]) == (768, 384)
            assert data["projection_matrix"] == [[768, 0, 384, 0], [0, 768, 192, 0], [0, 0, 1, 0]]


def test_bad_request_has_consistent_envelope_without_echoing_input():
    with TestClient(app) as client:
        response = client.post("/v2/reconstruction/jobs", json={"target_controls": "private-payload"})
        assert response.status_code == 422
        assert response.json()["success"] is False
        assert "private-payload" not in response.text


def test_bad_frame_is_rejected_before_queuing():
    with patch.object(state.executor, "submit") as submit, TestClient(app) as client:
        response = client.post("/v2/reconstruction/jobs", json={"device_id": "x", "frame_data_urls": ["not-an-image"]})
        assert response.status_code == 400
        submit.assert_not_called()
