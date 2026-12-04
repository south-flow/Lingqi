from dataclasses import dataclass, field
from typing import Any, Dict, List, Optional, Tuple, Literal

from pydantic import BaseModel, Field, field_validator


class Build3DRequest(BaseModel):
    pipeline: str
    manual_imported: bool
    target_controls: int


class StartTrackingRequest(BaseModel):
    pipeline: str
    device_name: str
    control: str
    spatial_description: str = ""
    anchor_ref: str = ""
    task_repr: Optional[dict] = None


class ManualStructuredAnalyzeRequest(BaseModel):
    mime_type: str = ""
    display_name: str = ""
    data_url: Optional[str] = None
    pdf_text: Optional[str] = None


class LlmChatRequest(BaseModel):
    model: str
    messages: list
    temperature: float = 0.2


class AndesVlChatRequest(BaseModel):
    model: str = ""
    messages: list = Field(default_factory=list)
    temperature: float = 0.2


class ManualIngestRequest(BaseModel):
    display_name: str = "manual"
    mime_type: str = ""
    data_url: Optional[str] = None
    image_data_urls: List[str] = Field(default_factory=list)
    pdf_text: Optional[str] = None
    barcode: Optional[str] = None
    use_llm: bool = True
    max_pages: int = 24


class BarcodeLookupRequest(BaseModel):
    raw_value: str
    device_hint: Optional[str] = None


class RuntimeConfigUpdateRequest(BaseModel):
    llm_endpoint: Optional[str] = None
    llm_base_url: Optional[str] = None
    llm_api_key: Optional[str] = None
    llm_model: Optional[str] = None
    vlm_model: Optional[str] = None
    bypass_proxy: Optional[bool] = None


class ReconstructionCreateRequest(BaseModel):
    device_id: str
    frame_paths: List[str] = Field(default_factory=list)
    frame_data_urls: List[str] = Field(default_factory=list)
    expected_frame_count: int = 0
    target_controls: int = 8
    run_command: Optional[List[str]] = None
    use_real_pipeline: bool = True
    output_dir: Optional[str] = None
    reconstruction_quality: Literal['surface', 'sparse'] = 'surface'
    capture_mode: Literal['orbit', 'turntable'] = 'orbit'
    target_box: Tuple[float, float, float, float] = (.25, .20, .75, .80)

    @field_validator('target_box')
    @classmethod
    def valid_target_box(cls, value):
        x0,y0,x1,y1 = value
        if not (0 <= x0 < x1 <= 1 and 0 <= y0 < y1 <= 1 and x1-x0 >= .05 and y1-y0 >= .05):
            raise ValueError('target_box must be a normalized nonempty rectangle')
        return value


class MultiViewObservation(BaseModel):
    view_id: str
    x: float
    y: float
    confidence: float
    projection_matrix: List[List[float]]


class BuildAnchorsRequest(BaseModel):
    device_id: str
    controls: List[dict]
    observations: Dict[str, List[MultiViewObservation]] = Field(default_factory=dict)
    reproj_threshold_px: float = 18.0
    min_views: int = 3
    frame_paths: List[str] = Field(default_factory=list)
    poses_url: Optional[str] = None
    auto_observe: bool = True
    confidence_threshold: float = 0.6


class RegionQaRequest(BaseModel):
    manual_id: str
    question: str
    image_b64: str
    bbox: List[float]
    top_k: int = 5
    model: Optional[str] = None


class Molmo2PointRequest(BaseModel):
    view_id: str = ""
    image_b64: str
    prompt: str
    model: str = "molmo2"


class ManualRagQueryRequest(BaseModel):
    manual_id: str
    query: str
    top_k: int = 5
    model: Optional[str] = None
    temperature: float = 0.2
    use_rag: bool = True


class ReconstructionRenderViewsRequest(BaseModel):
    views: List[str] = Field(default_factory=list)


class ApiErrorBody(BaseModel):
    code: str
    message: str
    detail: Optional[str] = None


class ApiErrorResponse(BaseModel):
    success: bool = False
    error: ApiErrorBody


class ApiSuccessResponse(BaseModel):
    success: bool = True
    data: Dict[str, Any]


class HealthLlmInfo(BaseModel):
    configured: bool
    endpoint: str
    model: str
    last_error: str


class HealthModelsInfo(BaseModel):
    molmo2_model: str
    sam2_cfg: str
    sam2_ckpt: str


class HealthResponse(BaseModel):
    status: str
    device: str
    models: HealthModelsInfo
    llm: HealthLlmInfo
    data_root: str


class GenericTaskStatusResponse(BaseModel):
    task_id: str
    status: str
    state: Optional[str] = None
    created_at: Optional[int] = None
    updated_at: Optional[int] = None
    error: Optional[str] = None
    manual_id: Optional[str] = None
    request: Optional[Dict[str, Any]] = None
    result: Optional[Dict[str, Any]] = None


class ManualStructuredAnalyzeResponse(BaseModel):
    knowledge: Dict[str, Any]
    fallback: bool


class LlmChatFallbackResponse(BaseModel):
    choices: List[Dict[str, Any]]
    error: str
    detail: str


class ManualIngestCreateResponse(BaseModel):
    task_id: str
    manual_id: str
    status: str


class ManualKnowledgeResponse(BaseModel):
    manual_id: str
    found: bool
    knowledge: Dict[str, Any] = Field(default_factory=dict)
    chunks: List[Dict[str, Any]] = Field(default_factory=list)


class CitationItem(BaseModel):
    chunk_id: Optional[str] = None
    control: Optional[str] = None
    page_no: Optional[int] = None


class ManualRagQueryResponse(BaseModel):
    answer: str
    citations: List[CitationItem] = Field(default_factory=list)
    matched_control: str = ""
    manual_id: Optional[str] = None


class Build3DResponse(BaseModel):
    pipeline: str
    gaussian_count: int
    anchor_count: int
    model_url: str
    preview_image_url: str
    point_summary: Dict[str, Any]


class ReconstructionCreateResponse(BaseModel):
    task_id: str
    status: str


class ReconstructionRenderView(BaseModel):
    view_id: str
    image_b64: str
    image_width: int
    image_height: int
    projection_matrix: Optional[List[List[float]]] = None
    source_frame_path: str
    source_type: str


class ReconstructionRenderViewsResponse(BaseModel):
    reconstruction_id: str
    views: List[ReconstructionRenderView] = Field(default_factory=list)
    status: str


class Molmo2PointResponse(BaseModel):
    status: str
    view_id: str = ""
    coord_space: Optional[str] = None
    x: Optional[float] = None
    y: Optional[float] = None
    norm_x: Optional[float] = None
    norm_y: Optional[float] = None
    image_width: Optional[int] = None
    image_height: Optional[int] = None
    confidence: Optional[float] = None
    model: Optional[str] = None


class AnchorItem(BaseModel):
    anchor_ref: str
    control: str
    position_3d: Dict[str, float]
    reprojection_error_px: float
    support_views: int


class BuildAnchorsResponse(BaseModel):
    device_id: str
    anchor_count: int
    anchors: List[AnchorItem] = Field(default_factory=list)
    observation_keys: List[str] = Field(default_factory=list)


class GetAnchorsResponse(BaseModel):
    device_id: str
    found: bool
    anchors: List[Dict[str, Any]] = Field(default_factory=list)
    created_at: Optional[int] = None
    auto_observe: Optional[bool] = None


class RegionQaResponse(BaseModel):
    answer: str
    citations: List[CitationItem] = Field(default_factory=list)
    matched_control: str = ""


class StartTrackingResponse(BaseModel):
    session_id: str
    confidence: float
    fps: str
    pipeline: str


@dataclass
class TrackingSession:
    session_id: str
    prompt: str
    device_name: str
    control: str
    anchor_ref: str
    spatial_description: str = ""
    steps: List[str] = field(default_factory=list)
    grounding_source: str = ""
    last_point: Optional[Tuple[float, float]] = None
    last_gray: Optional[Any] = None
    last_area_ratio: float = 0.0
    frame_idx: int = 0
    first_area_ratio: float = 0.0
    video_mode: bool = False
    init_points: Optional[List[Tuple[float, float]]] = None
    relocalize_hint: Optional[Tuple[float, float]] = None
    relocalize_norm_hint: Optional[Tuple[float, float]] = None
