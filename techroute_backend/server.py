import os
from fastapi import FastAPI, Request
from fastapi.exceptions import RequestValidationError
from starlette.middleware.trustedhost import TrustedHostMiddleware

from .schemas import ApiErrorResponse, ApiSuccessResponse, RuntimeConfigUpdateRequest
from .services.api_response import error_response, success_response
from .routers.manual import router as manual_router
from .routers.reconstruction import router as reconstruction_router
from .routers.localization import router as localization_router
from .routers.realtime import router as realtime_router
from .routers.agent import router as agent_router
from .routers.auth import router as auth_router
from .services import llm as llm_service
from .services import agentarts
from .services import model_runtime
from .services import reconstruction_engine
from .services import state as runtime_state
from .services import storage as storage_service


def create_app() -> FastAPI:
    app = FastAPI(title="TechRoute Backend")
    from .services.access_control import AccessTokenMiddleware
    app.add_middleware(AccessTokenMiddleware)
    if os.environ.get("TECHROUTE_LOOPBACK_ONLY") == "1":
        app.add_middleware(TrustedHostMiddleware, allowed_hosts=["localhost", "127.0.0.1"], www_redirect=False)
    runtime_state.init_task_store()

    @app.exception_handler(RequestValidationError)
    async def validation_error(request: Request, exc: RequestValidationError):
        # Preserve the error envelope without echoing credentials or image payloads.
        detail = "; ".join(".".join(map(str, item["loc"])) + ": " + item["msg"] for item in exc.errors())
        return error_response(422, "validation_error", "Invalid request fields.", detail[:1000])

    def _health_payload():
        mode = os.environ.get("TECHROUTE_BACKEND_MODE", "development")
        return success_response({
            "status": "ok",
            "mode": mode,
            "agentarts": agentarts.status(),
            "local_workflow": {"selected": os.environ.get("TECHROUTE_QA_PROVIDER") == "local_agents",
                               "roles": ["Supervisor", "ManualAgent", "VisionAgent", "SafetyAgent"],
                               "implementation": "deterministic_routing_and_validation_with_optional_llm_and_vision_tools"},
            "geometry_source": "colmap_sparse" if mode in {"full", "basic", "api"} and reconstruction_engine.available() else "template",
            "device": str(model_runtime.device),
            "models": model_runtime.get_runtime_status(),
            "llm": {
                "configured": llm_service.is_configured(),
                "endpoint": llm_service.llm_endpoint,
                "model": llm_service.llm_model,
                "vlm_model": llm_service.vlm_model,
                "last_error": llm_service.last_llm_error,
            },
            "data_root": str(storage_service.DATA_ROOT),
        })

    @app.get("/healthy", response_model=ApiSuccessResponse)
    def healthy():
        return _health_payload()

    @app.get("/health/live", include_in_schema=False)
    def live():
        return {"status": "ok", "service": "lingqi", "account_login": True}

    @app.get("/health", response_model=ApiSuccessResponse)
    def health_alias():
        return _health_payload()

    @app.get("/v2/config/runtime", response_model=ApiSuccessResponse)
    def get_runtime_config():
        return success_response(llm_service.get_config_summary())

    @app.post("/v2/config/runtime", response_model=ApiSuccessResponse, responses={403: {"model": ApiErrorResponse}})
    def update_runtime_config(req: RuntimeConfigUpdateRequest, request: Request):
        if (
            os.environ.get("TECHROUTE_ALLOW_RUNTIME_CONFIG") != "1"
            or os.environ.get("TECHROUTE_LOOPBACK_ONLY") == "1"
            or request.client is None
            or request.client.host not in {"127.0.0.1", "::1"}
            or "origin" in request.headers
        ):
            return error_response(403, "runtime_config_read_only", "Set the model configuration in techroute_backend/.env and restart.")
        summary = llm_service.update_config(
            llm_endpoint_val=req.llm_endpoint,
            llm_base_url_val=req.llm_base_url,
            llm_api_key_val=req.llm_api_key,
            llm_model_val=req.llm_model,
            vlm_model_val=req.vlm_model,
            bypass_proxy_val=req.bypass_proxy,
        )
        return success_response(summary)

    @app.get("/v2/tasks/{task_id}", response_model=ApiSuccessResponse, responses={404: {"model": ApiErrorResponse}})
    def v2_task_status(task_id: str):
        # 统一任务查询入口（SQLite 持久化），兼容客户端轮询逻辑。
        task = runtime_state.get_task(task_id)
        if task is None:
            return error_response(404, "task_not_found", "Task not found.", f"task_id={task_id}")
        return success_response(task)

    app.include_router(manual_router)
    app.include_router(reconstruction_router)
    app.include_router(localization_router)
    app.include_router(realtime_router)
    app.include_router(agent_router)
    app.include_router(auth_router)
    return app


app = create_app()

