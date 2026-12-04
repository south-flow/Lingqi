"""Competition demo and a read-only REST tool for an AgentArts workflow."""
import hmac
import os
import time
import uuid
from concurrent.futures import ThreadPoolExecutor, TimeoutError
from threading import BoundedSemaphore
from pathlib import Path

from fastapi import APIRouter, Header
from fastapi.responses import FileResponse
from pydantic import BaseModel, Field

from .manual import search_chunks
from ..schemas import ApiErrorResponse
from ..services import storage
from ..services import model_runtime
from ..schemas import BarcodeLookupRequest, ApiSuccessResponse
from .manual import v2_manual_lookup_barcode
from ..services.api_response import error_response, success_response

router = APIRouter(tags=["agentarts"])
_vision_pool = ThreadPoolExecutor(max_workers=1, thread_name_prefix="agent-tool")
_vision_slot = BoundedSemaphore(1)


def authorized(key):
    expected = os.environ.get("AGENTARTS_TOOL_KEY", "")
    return bool(expected) and hmac.compare_digest(expected.encode(), key.encode())


class RetrieveRequest(BaseModel):
    manual_id: str = Field(min_length=1, max_length=128)
    query: str = Field(min_length=1, max_length=4000)
    top_k: int = Field(default=4, ge=1, le=8)


class EvidenceItem(BaseModel):
    id: str = ""
    text: str = ""
    control: str = ""
    anchor_ref: str = ""
    page_no: int = 0


class EvidenceData(BaseModel):
    manual_id: str
    found: bool
    evidence: list[EvidenceItem]
    source: str


class EvidenceResponse(BaseModel):
    success: bool
    data: EvidenceData


@router.post("/v2/agent/tools/retrieve", operation_id="retrieveManualEvidence", response_model=EvidenceResponse,
             responses={code: {"model": ApiErrorResponse} for code in (400, 401, 404)})
def retrieve_manual_evidence(payload: RetrieveRequest, x_tool_key: str = Header(default="")):
    """Retrieve factual manual passages; does not generate instructions or call the agent recursively."""
    if not authorized(x_tool_key):
        return error_response(401, "tool_unauthorized", "Missing or invalid tool credential.")
    path = storage.record_path(storage.QA_DIR, payload.manual_id, ".json")
    index = storage.load_json(path) if path else None
    if index is None:
        return error_response(404, "manual_not_found", "Manual not found.")
    if (index.get("knowledge") or {}).get("source") in {"barcode_auto_created", "preset_barcode_library"}:
        return error_response(400, "unverified_manual", "Please import the real manual before using this tool.")
    selected = search_chunks(index.get("chunks", []), payload.query, payload.top_k)
    return success_response({"manual_id": payload.manual_id, "found": bool(selected),
                             "evidence": selected, "source": "uploaded_manual_index"})


@router.post("/v2/agent/tools/barcode", operation_id="lookupDeviceByBarcode", response_model=ApiSuccessResponse,
             responses={code: {"model": ApiErrorResponse} for code in (400, 401, 404)})
def lookup_device_by_barcode(payload: BarcodeLookupRequest, x_tool_key: str = Header(default="")):
    if not authorized(x_tool_key):
        return error_response(401, "tool_unauthorized", "Missing or invalid tool credential.")
    return v2_manual_lookup_barcode(payload)


class SegmentRequest(BaseModel):
    image_b64: str = Field(min_length=1, max_length=8_000_000)
    point_x: float = Field(ge=0, le=1, allow_inf_nan=False)
    point_y: float = Field(ge=0, le=1, allow_inf_nan=False)


def _segment_image(image, x, y):
    import numpy as np
    image.thumbnail((1024, 1024))
    mask, confidence = model_runtime.sam2_segment_with_point(image, (x*(image.width-1), y*(image.height-1)))
    ys, xs = np.where(mask > 0)
    return {"found": bool(len(xs)), "bbox_norm": [float(xs.min()/image.width), float(ys.min()/image.height),
            float((xs.max()+1)/image.width), float((ys.max()+1)/image.height)] if len(xs) else [],
            "confidence": float(confidence), "source": "sam2_point_prompt",
            "semantic_identity_verified": False, "area_ratio": float(np.mean(mask > 0))}


@router.post("/v2/agent/tools/segment", operation_id="segmentRegion", response_model=ApiSuccessResponse,
             responses={code: {"model": ApiErrorResponse} for code in (400, 401, 429, 503, 504)})
def segment_region(payload: SegmentRequest, x_tool_key: str = Header(default="")):
    if not authorized(x_tool_key):
        return error_response(401, "tool_unauthorized", "Missing or invalid tool credential.")
    return run_segment_tool(payload)


def run_segment_tool(payload: SegmentRequest):
    try:
        image = storage.decode_b64_to_pil(payload.image_b64)
    except ValueError:
        return error_response(400, "invalid_image", "A valid base64 image is required.")
    if not _vision_slot.acquire(blocking=False):
        return error_response(429, "vision_busy", "Vision inference is busy; retry later.")
    started = time.monotonic()
    try:
        future = _vision_pool.submit(_segment_image, image, payload.point_x, payload.point_y)
    except Exception:
        _vision_slot.release()
        raise
    # A timeout cannot interrupt native inference. Keep the slot occupied until
    # it really exits, so retries cannot accumulate unlimited expensive work.
    future.add_done_callback(lambda _: _vision_slot.release())
    try:
        result = future.result(timeout=30)
    except TimeoutError:
        return error_response(504, "vision_timeout", "Vision inference exceeded 30 seconds; result not verified.")
    except Exception:
        return error_response(503, "vision_unavailable", "SAM2 inference unavailable; result not verified.")
    return success_response({**result, "tool_call_id": uuid.uuid4().hex,
                             "latency_ms": round((time.monotonic()-started)*1000)})


class AgentRunRequest(BaseModel):
    query: str = Field(min_length=1, max_length=4000)
    manual_id: str = Field(default="", max_length=128)
    barcode: str = Field(default="", max_length=512)
    image_b64: str | None = Field(default=None, max_length=8_000_000)
    point_x: float | None = Field(default=None, ge=0, le=1, allow_inf_nan=False)
    point_y: float | None = Field(default=None, ge=0, le=1, allow_inf_nan=False)
    use_model: bool = True


@router.post("/v2/agent/run", response_model=ApiSuccessResponse)
def run_local_workflow(payload: AgentRunRequest):
    from ..services.local_agents import run
    return success_response(run(**payload.model_dump()))


@router.get("/v2/agent/runs/{run_id}", response_model=ApiSuccessResponse)
def get_local_run(run_id: str):
    path = storage.record_path(storage.DATA_ROOT/'agent_runs', run_id, '.json')
    data = storage.load_json(path) if path else None
    if data is None:
        return error_response(404, "run_not_found", "Local workflow receipt not found.")
    return success_response(data)


@router.get("/demo", include_in_schema=False)
def demo():
    return FileResponse(Path(__file__).resolve().parent.parent / "static" / "demo.html")
