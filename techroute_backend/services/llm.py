"""LLM 服务：支持 .env 加载、SSL 兼容、VLM 路由、结构化 JSON 抽取与运行时配置更新。"""

import json
import os
import ssl
import urllib.error
import urllib.request
from pathlib import Path
from typing import Any, Dict, List, Optional

_BACKEND_DIR = Path(__file__).resolve().parent.parent
_ENV_FILE = _BACKEND_DIR / ".env"


def _load_dotenv_defaults() -> Dict[str, str]:
    loaded: Dict[str, str] = {}
    if not _ENV_FILE.exists():
        return loaded
    try:
        for raw_line in _ENV_FILE.read_text(encoding="utf-8").splitlines():
            line = raw_line.strip()
            if not line or line.startswith("#") or "=" not in line:
                continue
            k, v = line.split("=", 1)
            k = k.strip()
            v = v.strip().strip('"').strip("'")
            if k:
                loaded[k] = v
                os.environ.setdefault(k, v)
    except Exception:
        pass
    return loaded


_load_dotenv_defaults()

llm_endpoint: str = os.environ.get("TECHROUTE_LLM_ENDPOINT", "https://api.siliconflow.cn/v1/chat/completions")
llm_model: str = os.environ.get("TECHROUTE_LLM_MODEL", "Qwen/Qwen2.5-7B-Instruct")
vlm_model: str = os.environ.get("TECHROUTE_VLM_MODEL", "Qwen/Qwen2.5-VL-72B-Instruct")
llm_api_key: str = os.environ.get("TECHROUTE_LLM_API_KEY", "")
bypass_proxy: bool = os.environ.get("TECHROUTE_USE_SYSTEM_PROXY", "0").strip() != "1"
last_llm_error: str = ""


def _save_dotenv_values(updates: Dict[str, str]) -> None:
    existing: Dict[str, str] = {}
    if _ENV_FILE.exists():
        try:
            for raw_line in _ENV_FILE.read_text(encoding="utf-8").splitlines():
                line = raw_line.strip()
                if line and not line.startswith("#") and "=" in line:
                    k, v = line.split("=", 1)
                    existing[k.strip()] = v.strip()
        except Exception:
            pass
    existing.update(updates)
    lines = [f"{k}={v}" for k, v in existing.items() if v != ""]
    _ENV_FILE.write_text("\n".join(lines) + ("\n" if lines else ""), encoding="utf-8")


def _build_ssl_context() -> ssl.SSLContext:
    try:
        import certifi  # type: ignore

        return ssl.create_default_context(cafile=certifi.where())
    except Exception:
        return ssl.create_default_context()


def _build_opener() -> urllib.request.OpenerDirector:
    handlers: List[Any] = [urllib.request.HTTPSHandler(context=_build_ssl_context())]
    if bypass_proxy:
        handlers.insert(0, urllib.request.ProxyHandler({}))
    return urllib.request.build_opener(*handlers)


def is_configured() -> bool:
    return bool(llm_api_key.strip())


def _mask_key(key: str) -> str:
    k = (key or "").strip()
    if not k:
        return ""
    if len(k) <= 8:
        return "***"
    return f"{k[:3]}***{k[-4:]}"


def get_config_summary() -> Dict[str, Any]:
    base_url = llm_endpoint
    if base_url.endswith("/chat/completions"):
        base_url = base_url[: -len("/chat/completions")]
    return {
        "llm_endpoint": llm_endpoint,
        "llm_base_url": base_url,
        "llm_model": llm_model,
        "vlm_model": vlm_model,
        "has_api_key": is_configured(),
        "masked_api_key": _mask_key(llm_api_key),
        "bypass_proxy": bypass_proxy,
        "last_error": last_llm_error,
    }


def update_config(
    llm_endpoint_val: Optional[str] = None,
    llm_base_url_val: Optional[str] = None,
    llm_api_key_val: Optional[str] = None,
    llm_model_val: Optional[str] = None,
    vlm_model_val: Optional[str] = None,
    bypass_proxy_val: Optional[bool] = None,
) -> Dict[str, Any]:
    global llm_endpoint, llm_model, vlm_model, llm_api_key, bypass_proxy
    env_updates: Dict[str, str] = {}

    if llm_endpoint_val and llm_endpoint_val.strip():
        llm_endpoint = llm_endpoint_val.strip()
        env_updates["TECHROUTE_LLM_ENDPOINT"] = llm_endpoint
    elif llm_base_url_val and llm_base_url_val.strip():
        b = llm_base_url_val.strip().rstrip("/")
        llm_endpoint = b if b.endswith("/chat/completions") else f"{b}/chat/completions"
        env_updates["TECHROUTE_LLM_ENDPOINT"] = llm_endpoint

    if llm_api_key_val is not None and llm_api_key_val.strip():
        llm_api_key = llm_api_key_val.strip()
        env_updates["TECHROUTE_LLM_API_KEY"] = llm_api_key

    if llm_model_val and llm_model_val.strip():
        llm_model = llm_model_val.strip()
        env_updates["TECHROUTE_LLM_MODEL"] = llm_model

    if vlm_model_val and vlm_model_val.strip():
        vlm_model = vlm_model_val.strip()
        env_updates["TECHROUTE_VLM_MODEL"] = vlm_model

    if bypass_proxy_val is not None:
        bypass_proxy = bool(bypass_proxy_val)
        env_updates["TECHROUTE_USE_SYSTEM_PROXY"] = "0" if bypass_proxy else "1"

    if env_updates:
        _save_dotenv_values(env_updates)
    return get_config_summary()


def _messages_have_images(messages: Any) -> bool:
    if not isinstance(messages, list):
        return False
    for msg in messages:
        if not isinstance(msg, dict):
            continue
        content = msg.get("content")
        if isinstance(content, list):
            for block in content:
                if isinstance(block, dict) and block.get("type") == "image_url":
                    return True
    return False


def call_llm_raw(payload: dict, timeout_sec: int = 90) -> Optional[dict]:
    """统一封装 OpenAI 兼容 LLM/VLM 调用，自动根据多模态消息路由到 VLM 并记录错误。"""
    global last_llm_error
    if not llm_api_key.strip():
        last_llm_error = "llm_api_key_missing"
        return None

    req_payload = dict(payload)
    has_images = _messages_have_images(req_payload.get("messages"))
    chosen_model = str(req_payload.get("model") or "").strip()
    if has_images and (not chosen_model or chosen_model == llm_model or "andesvl" in chosen_model.lower()):
        req_payload["model"] = vlm_model
    elif not chosen_model or "andesvl" in chosen_model.lower():
        req_payload["model"] = llm_model

    body = json.dumps(req_payload).encode("utf-8")
    try:
        req = urllib.request.Request(
            llm_endpoint,
            data=body,
            headers={"Authorization": f"Bearer {llm_api_key.strip()}", "Content-Type": "application/json"},
            method="POST",
        )
        opener = _build_opener()
        with opener.open(req, timeout=timeout_sec) as resp:
            last_llm_error = ""
            return json.loads(resp.read().decode("utf-8", errors="ignore"))
    except urllib.error.HTTPError as e:
        last_llm_error = f"http_error status={e.code}"
        return None
    except Exception as e:
        last_llm_error = type(e).__name__
        return None


def extract_text_from_response(obj: Optional[dict]) -> str:
    if not isinstance(obj, dict):
        return ""
    choices = obj.get("choices")
    if not isinstance(choices, list) or not choices:
        return ""
    message = choices[0].get("message", {}) if isinstance(choices[0], dict) else {}
    if not isinstance(message, dict):
        return ""
    content = message.get("content", "")
    if isinstance(content, list):
        return "\n".join(part["text"] for part in content if isinstance(part, dict) and isinstance(part.get("text"), str)).strip()
    if isinstance(content, str):
        return content.strip()
    return ""


def llm_extract_json(content: Any) -> Optional[dict]:
    # 从模型输出中提取第一个 JSON 对象片段。
    if isinstance(content, list):
        content = "\n".join(part["text"] for part in content if isinstance(part, dict) and isinstance(part.get("text"), str))
    if not isinstance(content, str):
        return None
    decoder = json.JSONDecoder()
    for start, char in enumerate(content):
        if char != "{":
            continue
        try:
            parsed, _ = decoder.raw_decode(content[start:])
            if isinstance(parsed, dict):
                return parsed
        except ValueError:
            continue
    return None


def call_llm_structured(payload: dict, timeout_sec: int = 90) -> Optional[dict]:
    # 组合调用：先请求模型，再做 JSON 解析。
    obj = call_llm_raw(payload, timeout_sec=timeout_sec)
    if obj is None:
        return None
    return llm_extract_json(extract_text_from_response(obj))
