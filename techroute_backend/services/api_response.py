from typing import Optional

from fastapi.responses import JSONResponse


def success_response(data: object) -> dict:
    return {"success": True, "data": data}


def error_response(status_code: int, code: str, message: str, detail: Optional[str] = None) -> JSONResponse:
    return JSONResponse(
        status_code=status_code,
        content={
            "success": False,
            "error": {
                "code": code,
                "message": message,
                "detail": detail,
            },
        },
    )
