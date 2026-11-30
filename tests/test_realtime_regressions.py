"""Offline regressions for stream ownership, bad frames and truthful geometry.

No weights, GPU or remote model calls are required; inference boundaries are mocked.
"""
import asyncio
import json
import threading
import time
import unittest
from unittest.mock import patch

import numpy as np
from PIL import Image
from starlette.websockets import WebSocketDisconnect

from techroute_backend.routers import realtime
from techroute_backend.schemas import StartTrackingRequest, TrackingSession
from techroute_backend.services import model_runtime, state


def session(sid="stream"):
    return TrackingSession(sid, "power button", "device", "power", "")


class FakeSocket:
    def __init__(self, messages=()):
        self.messages = list(messages)
        self.sent = []
        self.closed = None

    async def accept(self):
        pass

    async def receive_json(self):
        if not self.messages:
            raise WebSocketDisconnect()
        value = self.messages.pop(0)
        if isinstance(value, Exception):
            raise value
        return value

    async def send_json(self, value):
        # This mirrors Starlette's requirement that values be JSON serializable.
        json.dumps(value, allow_nan=False)
        self.sent.append(value)

    async def close(self, code=1000):
        self.closed = code


class GeometryRegressionTests(unittest.TestCase):
    def test_black_camera_frame_never_produces_confident_model_result(self):
        with patch.object(realtime.storage_service, "decode_b64_to_pil", return_value=Image.new("RGB", (32, 32), "black")), \
             patch.object(model_runtime, "sam2_segment_with_point", side_effect=AssertionError("must not infer on black startup frame")):
            with self.assertRaisesRegex(ValueError, "相机画面"):
                realtime._process_frame(session(), {"frame_id": 1, "image_b64": "black_fixture"})

    def test_empty_mask_has_no_invented_outline(self):
        result = model_runtime.extract_mask_geometry(np.zeros((20, 30)), (10, 15))
        self.assertEqual(result["area_ratio"], 0)
        self.assertEqual(result["bbox_norm"], [])
        self.assertEqual(result["polygon_norm"], [])

    def test_vlm_coordinates_must_be_explicit_and_finite(self):
        for text in ('{"confidence":0.9,"reason":"button 2 not found"}',
                     '{"point_norm":[NaN,0.5]}', '{"point_norm":[1.1,0.5]}',
                     '{"point_norm":[true,0.5]}', 'there are 2 buttons, confidence 0.9',
                     '{"bbox_norm":[0.8,0.2,0.1,0.5]}'):
            with self.subTest(text=text):
                self.assertIsNone(model_runtime._parse_vlm_point(text, 640, 480))
        self.assertEqual(model_runtime._parse_vlm_point('{"point_norm":[0.25,0.5]}', 640, 480), (160, 240))
        self.assertEqual(model_runtime._parse_vlm_point('{"point":[200,100]}', 640, 480), (200, 100))
        self.assertEqual(model_runtime._parse_vlm_point('{"point_norm":[1,1]}', 640, 480), (639, 479))

    def test_empty_sam_mask_cannot_keep_high_confidence(self):
        class Predictor:
            def set_image(self, image):
                pass

            def predict(self, **kwargs):
                return np.zeros((1, 20, 30)), np.array([0.98]), None
        with patch.object(model_runtime, "ensure_sam2_loaded"), patch.object(model_runtime, "sam2_image_predictor", Predictor()):
            _, confidence = model_runtime.sam2_segment_with_point(Image.new("RGB", (30, 20)), (15, 10))
        self.assertEqual(confidence, 0)

    def test_resolution_change_discards_old_pixel_coordinates(self):
        current = session()
        current.last_gray = np.ones((40, 40))
        current.last_point = (35, 35)
        mask = np.zeros((20, 20))
        mask[5:10, 5:10] = 1
        with patch.object(realtime.storage_service, "decode_b64_to_pil", return_value=Image.new("RGB", (20, 20), "white")), \
             patch.object(model_runtime, "ground_control_point", return_value=(7.0, 7.0, "cloud_vlm")) as ground, \
             patch.object(model_runtime, "sam2_segment_with_point", return_value=(mask, .9)):
            result = realtime._process_frame(current, {"frame_id": 5, "image_b64": "fixture"})
        ground.assert_called_once()
        self.assertTrue(result["relocalized"])
        self.assertEqual(result["drift_pixels"], 0)
        self.assertGreaterEqual(result["processing_ms"], 0)

    def test_empty_frame_mask_reports_explicit_failure(self):
        current = session()
        with patch.object(realtime.storage_service, "decode_b64_to_pil", return_value=Image.new("RGB", (20, 20), "white")), \
             patch.object(model_runtime, "ground_control_point", return_value=(7.0, 7.0, "cloud_vlm")), \
             patch.object(model_runtime, "sam2_segment_with_point", return_value=(np.zeros((20, 20)), .9)):
            result = realtime._process_frame(current, {"frame_id": 6, "image_b64": "fixture"})
        self.assertEqual(result["confidence"], 0)
        self.assertEqual(result["error_code"], "empty_mask")
        self.assertTrue(result["error"])
        self.assertEqual(result["control"], current.control)
        self.assertEqual(result["bbox_norm"], [])
        self.assertEqual(result["polygon_norm"], [])
        self.assertIsNone(current.last_point)


class StreamRegressionTests(unittest.IsolatedAsyncioTestCase):
    def setUp(self):
        state.sessions.clear()
        state.active_sessions.clear()
        state.session_created_at.clear()

    def tearDown(self):
        self.setUp()

    async def test_bad_frame_and_bad_messages_do_not_kill_next_frame(self):
        current = session()
        state.sessions[current.session_id] = current
        sock = FakeSocket([[], json.JSONDecodeError("bad JSON", "", 0),
                           {"type": "frame", "frame_id": 1, "image_b64": "bad"},
                           {"type": "frame", "frame_id": 2, "image_b64": "good"}])
        owner_thread = threading.get_ident()
        worker_threads = []

        def processor(current, payload):
            worker_threads.append(threading.get_ident())
            if payload["image_b64"] == "bad":
                raise ValueError("private upstream credentials must not leak")
            return {"type": "tracking_result", "frame_id": payload["frame_id"], "confidence": .9}

        with patch.object(realtime, "_process_frame", side_effect=processor):
            await realtime.ws_tracking(sock, current.session_id)
        results = [value for value in sock.sent if value["type"] == "tracking_result"]
        self.assertEqual([value["frame_id"] for value in results], [1, 2])
        self.assertEqual(results[0]["confidence"], 0)
        self.assertNotIn("private", str(results[0]))
        self.assertEqual(results[1]["confidence"], .9)
        self.assertTrue(all(thread != owner_thread for thread in worker_threads))
        self.assertNotIn(current.session_id, state.sessions)
        self.assertNotIn(current.session_id, state.active_sessions)

    async def test_duplicate_connection_does_not_delete_owner_session(self):
        current = session()
        state.sessions[current.session_id] = current
        state.active_sessions.add(current.session_id)
        sock = FakeSocket()
        await realtime.ws_tracking(sock, current.session_id)
        self.assertEqual(sock.closed, 1008)
        self.assertIs(state.sessions[current.session_id], current)
        self.assertIn(current.session_id, state.active_sessions)

    async def test_failed_frame_after_target_switch_preserves_control(self):
        current = session()
        state.sessions[current.session_id] = current
        sock = FakeSocket([{"type": "switch_control", "control": "cancel"},
                           {"type": "frame", "frame_id": 2, "image_b64": "bad"}])
        with patch.object(realtime, "_process_frame", side_effect=ValueError("bad frame")):
            await realtime.ws_tracking(sock, current.session_id)
        result = next(value for value in sock.sent if value["type"] == "tracking_result")
        self.assertEqual(result["control"], "cancel")
        self.assertEqual(result["frame_id"], 2)
        self.assertEqual(result["error_code"], "frame_processing_failed")
        self.assertTrue(result["error"])

    async def test_relocalize_clears_previous_hint(self):
        current = session()
        current.relocalize_hint = (10, 10)
        current.init_points = [(20, 20)]
        state.sessions[current.session_id] = current
        sock = FakeSocket([{"type": "relocalize"}])
        await realtime.ws_tracking(sock, current.session_id)
        self.assertIsNone(current.relocalize_hint)
        self.assertIsNone(current.init_points)

    def test_abandoned_sessions_expire_but_active_streams_remain(self):
        for sid in ("abandoned", "active"):
            state.sessions[sid] = session(sid)
            state.session_created_at[sid] = time.monotonic() - 1000
        state.active_sessions.add("active")
        with state.session_lock:
            state.prune_pending_sessions()
        self.assertNotIn("abandoned", state.sessions)
        self.assertIn("active", state.sessions)

    def test_start_reports_loaded_state_and_no_invented_fps(self):
        with patch.object(model_runtime, "get_runtime_status", return_value={"sam2_ckpt_exists": True, "sam2_loaded": False}):
            result = realtime.start_tracking(StartTrackingRequest(pipeline="sam2", device_name="device", control="power"))
        self.assertFalse(result["data"]["sam2_ready"])
        self.assertTrue(result["data"]["sam2_weights_available"])
        self.assertEqual(result["data"]["fps"], "待测量")


if __name__ == "__main__":
    unittest.main()
