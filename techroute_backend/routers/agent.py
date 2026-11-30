"""Competition demo and a read-only REST tool for an AgentArts workflow."""
import hmac
import os
from pathlib import Path

from fastapi import APIRouter, Header
from fastapi.responses import FileResponse
from pydantic import BaseModel, Field

from .manual import search_chunks
from ..schemas import ApiErrorResponse
from ..services import storage
from ..services.api_response import error_response, success_response

router = APIRouter(tags=["agentarts"])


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
    expected = os.environ.get("AGENTARTS_TOOL_KEY", "")
    if not expected or not hmac.compare_digest(expected.encode(), x_tool_key.encode()):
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


@router.get("/demo", include_in_schema=False)
def demo():
    return FileResponse(Path(__file__).resolve().parent.parent / "static" / "demo.html")
