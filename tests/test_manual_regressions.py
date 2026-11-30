"""Offline regressions for knowledge retrieval, image QA and 3D anchors.

Run from the repo root: python -m unittest discover -s tests -p test_manual_regressions.py
No remote model calls or pretrained weights are used.
"""
import json
import os
import tempfile
import unittest
from pathlib import Path
from unittest.mock import patch

os.environ.setdefault("TECHROUTE_DISABLE_MODEL_LOAD", "1")

from fastapi import FastAPI
from fastapi.testclient import TestClient
from PIL import Image

from techroute_backend.routers import localization, manual
from techroute_backend.schemas import BuildAnchorsRequest, ManualIngestRequest, MultiViewObservation
from techroute_backend.services import llm, storage


P0 = [[100, 0, 0, 0], [0, 100, 0, 0], [0, 0, 1, 0]]
P1 = [[100, 0, 0, -100], [0, 100, 0, 0], [0, 0, 1, 0]]


def observation(view, x, projection, y=10.0):
    return MultiViewObservation(view_id=view, x=x, y=y, confidence=0.9, projection_matrix=projection)


class KnowledgeAndGeometryTests(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.root = Path(self.tmp.name)
        for attr in ("QA_DIR", "ANCHOR_DIR", "MANUAL_DIR", "RECON_DIR"):
            directory = self.root / attr
            directory.mkdir()
            mock = patch.object(storage, attr, directory)
            mock.start()
            self.addCleanup(mock.stop)
        self.addCleanup(self.tmp.cleanup)
        no_model = patch.object(llm, "is_configured", return_value=False)
        no_model.start()
        self.addCleanup(no_model.stop)
        self.app = FastAPI()
        self.app.include_router(manual.router)
        self.app.include_router(localization.router)
        self.client = TestClient(self.app)
        self.addCleanup(self.client.close)
        self.chunks = [{"id": "power", "control": "电源键", "text": "control:电源键 description:打开电源 steps:按下电源键"},
                       {"id": "timer", "control": "定时键", "text": "control:定时键 description:预约时间 steps:按定时键调整预约"}]
        storage.save_json(storage.QA_DIR / "device.json", {"chunks": self.chunks})
        self.picture = storage.encode_pil_to_b64(Image.new("RGB", (100, 80), "white"))

    def test_chinese_query_selects_matching_control(self):
        self.assertEqual(manual.search_chunks(self.chunks, "如何调整预约时间")[0]["id"], "timer")

    def test_unrelated_query_has_no_false_citations_or_model_call(self):
        with patch.object(llm, "call_llm_raw", side_effect=AssertionError("must not call cloud")):
            result = self.client.post("/v2/manual/rag/query", json={"manual_id": "device", "query": "quantum neutrino"})
        self.assertEqual(result.status_code, 200)
        self.assertEqual(result.json()["data"]["citations"], [])
        self.assertEqual(result.json()["data"]["matched_control"], "")
        self.assertIn("没有匹配", result.json()["data"]["answer"])

    def test_invalid_image_is_client_error(self):
        response = self.client.post("/v2/localization/molmo2/point", json={"image_b64": "not_an_image", "prompt": "button"})
        self.assertEqual(response.status_code, 400)

    def test_empty_region_question_is_client_error(self):
        response = self.client.post("/v2/qa/region", json={"manual_id": "device", "question": " ", "image_b64": self.picture, "bbox": [0, 0, 20, 20]})
        self.assertEqual(response.status_code, 400)

    def test_invalid_region_box_is_client_error(self):
        for box in ([20, 20, 10, 10], [], [110, 0, 120, 10]):
            with self.subTest(box=box):
                response = self.client.post("/v2/qa/region", json={"manual_id": "device", "question": "电源键", "image_b64": self.picture, "bbox": box})
                self.assertEqual(response.status_code, 400)

    def test_crop_preserves_pixel_space_and_fractional_bounds(self):
        crop = localization.crop_with_bbox(Image.new("RGB", (100, 80)), [10.2, 20.1, 30.8, 40.9])
        self.assertEqual(crop.size, (25, 25))
        with self.assertRaises(ValueError):
            localization.crop_with_bbox(crop, [0, 0, float("nan"), 1])

    def test_region_qa_returns_actual_retrieved_citation(self):
        response = self.client.post("/v2/qa/region", json={"manual_id": "device", "question": "预约时间", "image_b64": self.picture, "bbox": [0, 0, 50, 50]})
        self.assertEqual(response.status_code, 200)
        self.assertEqual(response.json()["data"]["matched_control"], "定时键")

    def test_triangulates_known_point(self):
        tri = localization.triangulate_dlt([observation("view_0", 20, P0), observation("view_1", 0, P1)])
        self.assertIsNotNone(tri)
        for actual, expected in zip(tri, (1, 0.5, 5, 0)):
            self.assertAlmostEqual(actual, expected, places=6)

    def test_identical_camera_is_degenerate(self):
        self.assertIsNone(localization.triangulate_dlt([observation("a", 20, P0), observation("b", 20, P0)]))

    def test_duplicate_view_cannot_satisfy_minimum(self):
        self.assertIsNone(localization.triangulate_dlt([observation("a", 20, P0), observation("a", 0, P1)]))

    def test_malformed_and_nonfinite_matrices_do_not_crash(self):
        observations = [observation("a", 20, P0), observation("b", 0, [[0], [0, 1]]), observation("c", 0, [[float("nan"), 0, 0, 0], [0, 1, 0, 0], [0, 0, 1, 0]])]
        self.assertIsNone(localization.triangulate_dlt(observations))

    def test_invalid_observation_does_not_pollute_valid_error(self):
        observations = [observation("a", 20, P0), observation("b", 0, P1), observation("bad", 0, [[0]])]
        self.assertAlmostEqual(localization.triangulate_dlt(observations)[2], 5)

    def test_behind_camera_is_rejected(self):
        self.assertIsNone(localization.triangulate_dlt([observation("a", -20, P0, -10), observation("b", 0, P1, -10)]))

    def test_empty_build_does_not_erase_existing_anchors(self):
        path = storage.ANCHOR_DIR / "device.json"
        storage.save_json(path, {"anchors": [{"anchor_ref": "existing"}]})
        result = localization.v2_build_anchors(BuildAnchorsRequest(device_id="device", controls=[{"control": "power"}], auto_observe=False))
        self.assertEqual(result["data"]["status"], "no_valid_anchors")
        self.assertEqual(storage.load_json(path)["anchors"][0]["anchor_ref"], "existing")

    def test_auto_observation_uses_cloud_grounding_and_consistent_ref(self):
        paths = []
        for i in (0, 1):
            path = storage.RECON_DIR / f"frame_{i:04}.png"
            Image.new("RGB", (100, 80), "white").save(path)
            paths.append(str(path))
        # Point lies at (1, 0.5, 5), with a visible image-space centre.
        p0 = [[100, 0, 30, 0], [0, 100, 30, 0], [0, 0, 1, 0]]
        p1 = [[100, 0, 30, -100], [0, 100, 30, 0], [0, 0, 1, 0]]
        request = BuildAnchorsRequest(device_id="device", controls=[{"control": "power"}], frame_paths=paths, min_views=2)
        with patch.object(localization, "load_projection_map", return_value={"view_0": p0, "view_1": p1}), patch.object(localization.model_runtime, "ground_control_point", side_effect=[(50, 40, "cloud_vlm"), (30, 40, "cloud_vlm")]) as ground:
            result = localization.v2_build_anchors(request)
        self.assertEqual(ground.call_count, 2)
        self.assertEqual(result["data"]["anchor_count"], 1)
        self.assertEqual(result["data"]["anchors"][0]["anchor_ref"], "anchor_1")

    def test_salience_is_not_claimed_as_identified_3d_control(self):
        path = storage.RECON_DIR / "frame_0000.png"
        Image.new("RGB", (100, 80)).save(path)
        request = BuildAnchorsRequest(device_id="device", controls=[{"control": "power"}], frame_paths=[str(path)])
        with patch.object(localization, "load_projection_map", return_value={"view_0": P0}), patch.object(localization.model_runtime, "ground_control_point", return_value=(50, 40, "spatial_salience")):
            self.assertEqual(localization.auto_generate_observations(request), {})

    def test_auto_observation_scales_to_projection_image_dimensions(self):
        path = storage.RECON_DIR / "frame_0000.png"
        Image.new("RGB", (200, 160)).save(path)
        poses = storage.RECON_DIR / "poses.json"
        storage.save_json(poses, {"views": [{"view_id": "view_0", "projection_matrix": P0, "image_width": 100, "image_height": 80}]})
        request = BuildAnchorsRequest(device_id="device", controls=[{"control": "power"}], frame_paths=[str(path)], poses_url=str(poses))
        with patch.object(localization.model_runtime, "ground_control_point", return_value=(50, 40, "cloud_vlm")):
            observations = localization.auto_generate_observations(request)
        point = observations["anchor_1"][0]
        self.assertEqual((point.x, point.y), (25, 20))

    def test_llm_field_types_are_normalized_without_crashing(self):
        malformed = {"device_name": "device", "controls": [{"control": "POWER", "module": 1, "confidence": "unknown", "anchor_ref": 12}, {"control": "TIMER", "confidence": 0}]}
        with patch.object(llm, "is_configured", return_value=True), patch.object(llm, "call_llm_structured", return_value=malformed):
            knowledge = manual.build_manual_knowledge(ManualIngestRequest(pdf_text="POWER and TIMER buttons"))
        self.assertEqual(knowledge["controls"][0]["confidence"], 0.85)
        self.assertEqual(knowledge["controls"][1]["confidence"], 0)
        self.assertEqual(knowledge["controls"][0]["module"], "1")

    def test_image_data_url_and_invalid_bytes(self):
        self.assertEqual(storage.decode_b64_to_pil("data:image/png;base64," + self.picture).size, (100, 80))
        with self.assertRaises(ValueError):
            storage.decode_b64_to_pil("%not base64")

    def test_atomic_write_failure_keeps_previous_document(self):
        path = self.root / "record.json"
        storage.save_json(path, {"version": 1})
        with patch.object(storage.os, "replace", side_effect=OSError("test write failure")):
            with self.assertRaises(OSError):
                storage.save_json(path, {"version": 2})
        self.assertEqual(storage.load_json(path), {"version": 1})
        self.assertEqual(list(self.root.glob("*.tmp")), [])

    def test_json_non_object_is_treated_as_invalid_record(self):
        path = self.root / "bad.json"
        path.write_text("[]", encoding="utf-8")
        self.assertIsNone(storage.load_json(path))


class LlmResponseTests(unittest.TestCase):
    def test_malformed_chat_responses_return_no_text(self):
        for response in (None, [], {}, {"choices": []}, {"choices": [None]}, {"choices": [{"message": None}]}, {"choices": [{"message": {"content": [{"text": None}]}}]}):
            with self.subTest(response=response), patch.object(llm, "call_llm_raw", return_value=response):
                self.assertIsNone(llm.call_llm_structured({}))

    def test_structured_json_extractor_reads_first_complete_object(self):
        self.assertEqual(llm.llm_extract_json('```json\n{"controls": []}\n```\nextra {"note": "ignored"}'), {"controls": []})


if __name__ == "__main__":
    unittest.main()
