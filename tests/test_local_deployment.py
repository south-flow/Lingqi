import json
import runpy
from pathlib import Path

import pytest
from fastapi import FastAPI, WebSocket
from fastapi.testclient import TestClient
from starlette.websockets import WebSocketDisconnect
from techroute_backend.services.access_control import AccessTokenMiddleware
from techroute_backend.services import storage


def test_optional_access_token_protects_http_and_websocket(monkeypatch):
    monkeypatch.setenv('TECHROUTE_ACCESS_TOKEN', 'test-only')
    app = FastAPI(); app.add_middleware(AccessTokenMiddleware)
    @app.get('/private')
    def private(): return {'ok': True}
    @app.get('/health/live')
    def health(): return {'status': 'ok'}
    @app.websocket('/stream')
    async def stream(socket: WebSocket):
        await socket.accept(); await socket.send_text('ok'); await socket.close()
    with TestClient(app) as client:
        assert client.get('/private').status_code == 401
        assert client.get('/private', headers={'Authorization': 'Bearer test-only'}).status_code == 200
        assert client.get('/health/live').status_code == 200
        with pytest.raises(WebSocketDisconnect):
            with client.websocket_connect('/stream'): pass
        with client.websocket_connect('/stream', headers={'Authorization': 'Bearer test-only'}) as ws:
            assert ws.receive_text() == 'ok'


def test_knowledge_export_retains_ids_and_unknown_pages_without_cloud_claim(tmp_path, monkeypatch):
    monkeypatch.setattr(storage, 'QA_DIR', tmp_path)
    storage.save_json(tmp_path/'test.json', {'chunks': [{'id': 'a', 'text': '测试说明书原文', 'page_no': 0}]})
    export = runpy.run_path(str(Path(__file__).resolve().parents[1]/'scripts/export_knowledge.py'))['export']
    manifest = export('test', tmp_path/'out')
    assert manifest['platform_ingestion'] == 'not_performed'
    assert 'page=unknown' in (tmp_path/'out/manual.txt').read_text(encoding='utf-8')
    assert json.loads((tmp_path/'out/chunks.jsonl').read_text(encoding='utf-8'))['manual_id'] == 'test'
    with pytest.raises(FileExistsError): export('test', tmp_path/'out')
    with pytest.raises(ValueError): export('../test', tmp_path/'escape')
