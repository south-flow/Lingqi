import json
from unittest.mock import patch

import numpy as np
from fastapi import FastAPI
from fastapi.testclient import TestClient
from PIL import Image
import pytest

from techroute_backend.routers import manual, agent
from techroute_backend.services import agentarts, storage


@pytest.fixture
def client(tmp_path, monkeypatch):
    monkeypatch.setattr(storage, 'MANUAL_DIR', tmp_path)
    monkeypatch.setattr(storage, 'QA_DIR', tmp_path)
    monkeypatch.setenv('AGENTARTS_TOOL_KEY', 'test-key')
    monkeypatch.setenv('TECHROUTE_QA_PROVIDER', 'local')
    app = FastAPI()
    app.include_router(manual.router)
    app.include_router(agent.router)
    with TestClient(app) as client:
        yield client


def test_barcode_does_not_match_device_name_substring(client, tmp_path):
    storage.save_json(tmp_path/'manual.json', {'manual_id': 'manual', 'knowledge': {'device_name': 'A1'}})
    assert client.post('/v2/manual/lookup_barcode', json={'raw_value': 'A123456'}).status_code == 404
    assert client.post('/v2/manual/lookup_barcode', json={'raw_value': 'A1'}).status_code == 200


def test_rag_returns_excerpt_unknown_page_and_explicit_fallback(client, tmp_path):
    storage.save_json(tmp_path/'manual.json', {'chunks': [{'id': 'one', 'control': '定时键', 'text': '定时键调整预约时间', 'page_no': 0}]})
    with patch.object(manual.llm_service, 'is_configured', return_value=True), patch.object(manual.llm_service, 'call_llm_raw', return_value=None):
        result = client.post('/v2/manual/rag/query', json={'manual_id': 'manual', 'query': '定时键'}).json()['data']
    assert result['citations'][0]['text'] == '定时键调整预约时间'
    assert result['citations'][0]['page_no'] == 0
    assert result['fallback_reason'] == 'model_unavailable'
    assert result['trace'][0]['component'] == 'backend'
    assert result.get('execution_id') is None


def test_cloud_success_requires_execution_receipt():
    event = {'event': 'workflow_finished', 'data': {'status': {'code': 1, 'desc': 'succeeded'}, 'outputs': {'responseContent': 'answer'}}}
    with pytest.raises(agentarts.AgentArtsError, match='execution_id'):
        agentarts.parse_events(['data: '+json.dumps(event)])
    with pytest.raises(agentarts.AgentArtsError):
        agentarts.parse_events(['data: {"event":"workflow_blocked"}'])


def test_all_tools_require_key_and_segment_keeps_identity_unverified(client):
    encoded = storage.encode_pil_to_b64(Image.new('RGB', (10, 10), 'white'))
    payload = {'image_b64': encoded, 'point_x': .5, 'point_y': .5}
    assert client.post('/v2/agent/tools/segment', json=payload).status_code == 401
    assert client.post('/v2/agent/tools/barcode', json={'raw_value': 'unknown'}).status_code == 401
    with patch.object(agent.model_runtime, 'sam2_segment_with_point', return_value=(np.ones((10, 10)), .95)):
        result = client.post('/v2/agent/tools/segment', json=payload, headers={'X-Tool-Key': 'test-key'}).json()['data']
    assert result['found'] and not result['semantic_identity_verified']
    assert result['bbox_norm'] == [0, 0, 1, 1]
    assert result['tool_call_id'] and 'execution_id' not in result
    assert client.post('/v2/agent/tools/segment', json={**payload, 'image_b64': 'bad'}, headers={'X-Tool-Key': 'test-key'}).status_code == 400
    assert client.post('/v2/agent/tools/segment', json={**payload, 'point_x': 2}, headers={'X-Tool-Key': 'test-key'}).status_code == 422


def test_segment_failure_is_not_success(client):
    payload = {'image_b64': storage.encode_pil_to_b64(Image.new('RGB', (10, 10))), 'point_x': .5, 'point_y': .5}
    with patch.object(agent.model_runtime, 'sam2_segment_with_point', side_effect=RuntimeError('private details')):
        response = client.post('/v2/agent/tools/segment', json=payload, headers={'X-Tool-Key': 'test-key'})
    assert response.status_code == 503
    assert 'private details' not in response.text
