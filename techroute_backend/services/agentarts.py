"""AgentArts published workflow adapter. Credentials remain on the backend.

Contract: start inputs = query, manual_id, context; final responseContent = answer.
Only a successful workflow_finished event counts as a cloud result.
"""
import json
import os
import time
import urllib.error
import urllib.parse
import urllib.request
import uuid

from . import llm


class AgentArtsError(RuntimeError):
    pass


def enabled():
    return os.environ.get("TECHROUTE_QA_PROVIDER", "local").lower() == "agentarts"


def status():
    return {
        "selected": enabled(),
        "configured": bool(os.environ.get("AGENTARTS_INVOKE_URL") and os.environ.get("AGENTARTS_API_KEY")),
        "mode": "published",
        "connection_check": "not_performed_by_health",
    }


def parse_events(lines):
    """Read bounded SSE, ignoring intermediate/reasoning outputs; reject incomplete runs."""
    total = 0
    for raw in lines:
        total += len(raw)
        if total > 2_000_000:
            raise AgentArtsError("agentarts_response_too_large")
        try:
            line = raw.decode("utf-8").strip() if isinstance(raw, bytes) else raw.strip()
            if not line.startswith("data:"):
                continue
            value = line[5:].strip()
            if not value or value == "[DONE]":
                continue
            event = json.loads(value)
            if not isinstance(event, dict):
                raise ValueError()
            kind = event.get("event")
            data = event.get("data") or {}
            if kind in {"error", "exception", "node_wait", "workflow_blocked"}:
                raise AgentArtsError("agentarts_execution_failed_or_waiting")
            if kind == "workflow_finished":
                state = data.get("status") or {}
                if state.get("desc") != "succeeded" or state.get("code") not in (0, 1) or data.get("error_code") not in (None, 0, "0"):
                    raise AgentArtsError("agentarts_workflow_failed")
                answer = (data.get("outputs") or {}).get("responseContent")
                if not isinstance(answer, str) or not answer.strip():
                    raise AgentArtsError("agentarts_empty_answer")
                execution_id = data.get("execution_id")
                if not isinstance(execution_id, str) or not execution_id.strip():
                    raise AgentArtsError("agentarts_missing_execution_id")
                return {"answer": answer.strip(), "execution_id": execution_id}
        except (ValueError, TypeError, AttributeError, UnicodeError) as exc:
            raise AgentArtsError("agentarts_invalid_response") from exc
    raise AgentArtsError("agentarts_incomplete_stream")


class _NoRedirect(urllib.request.HTTPRedirectHandler):
    def redirect_request(self, *args, **kwargs):
        # Never forward the credential to a redirect destination.
        return None


def invoke(query, manual_id, context):
    endpoint = os.environ.get("AGENTARTS_INVOKE_URL", "").strip()
    key = os.environ.get("AGENTARTS_API_KEY", "").strip()
    url = urllib.parse.urlsplit(endpoint)
    if not key or url.scheme != "https" or not url.hostname or url.username or url.password or url.query or url.fragment or not url.path.endswith("/invocations"):
        raise AgentArtsError("agentarts_not_configured")
    request_id = uuid.uuid4().hex
    payload = {"inputs": {"query": query, "manual_id": manual_id, "context": context}}
    request = urllib.request.Request(endpoint, data=json.dumps(payload, ensure_ascii=False).encode(), headers={
        "Authorization": "Bearer " + key,
        "Content-Type": "application/json",
        "Accept": "text/event-stream",
        "X-Invoke-Mode": "published",
        "x-hw-agentarts-session-id": uuid.uuid4().hex,
        "X-Request-Id": request_id,
    }, method="POST")
    opener = urllib.request.build_opener(_NoRedirect(), urllib.request.HTTPSHandler(context=llm._build_ssl_context()))
    started = time.monotonic()
    try:
        with opener.open(request, timeout=45) as response:
            def bounded_lines():
                while True:
                    if time.monotonic() - started > 50:
                        raise AgentArtsError("agentarts_timeout")
                    line = response.readline(2_000_001)
                    if not line:
                        break
                    yield line
            result = parse_events(bounded_lines())
    except (urllib.error.URLError, TimeoutError, OSError) as exc:
        # Upstream bodies/URLs may contain credentials or private prompts.
        raise AgentArtsError("agentarts_unavailable") from exc
    return {**result, "provider": "agentarts", "request_id": request_id,
            "latency_ms": round((time.monotonic() - started) * 1000)}
