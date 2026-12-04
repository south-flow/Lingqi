import json
from pathlib import Path
from unittest.mock import patch

import pytest
from fastapi import FastAPI
from fastapi.testclient import TestClient

from techroute_backend.services import local_agents, storage
from techroute_backend.routers import agent, manual


@pytest.fixture
def setup(tmp_path, monkeypatch):
    monkeypatch.setattr(storage, 'DATA_ROOT', tmp_path)
    monkeypatch.setattr(storage, 'QA_DIR', tmp_path/'qa')
    monkeypatch.setattr(storage, 'MANUAL_DIR', tmp_path/'manuals')
    storage.QA_DIR.mkdir(); storage.MANUAL_DIR.mkdir()
    storage.save_json(storage.QA_DIR/'one.json', {'chunks': [{'id': 'power', 'control': '电源键',
        'page_no': 0, 'text': '清洁前断开电源。按下电源键开启设备。'}]})
    monkeypatch.setenv('TECHROUTE_QA_PROVIDER', 'local_agents')
    monkeypatch.setenv('TECHROUTE_LOCAL_AGENT_USE_MODEL', '0')
    app = FastAPI(); app.include_router(agent.router); app.include_router(manual.router)
    with TestClient(app) as client:
        yield client, tmp_path


def test_app_rag_routes_to_local_workflow_and_persists_actual_roles(setup):
    client, root = setup
    result = client.post('/v2/manual/rag/query', json={'manual_id': 'one', 'query': '电源键怎么使用'}).json()['data']
    assert result['provider'] == 'local_agents' and result['execution_id'] is None
    assert '清洁前断开电源' in result['answer']
    assert [row['role'] for row in result['trace']] == ['Supervisor', 'ManualAgent', 'SafetyAgent', 'Supervisor']
    saved = client.get('/v2/agent/runs/'+result['local_run_id']).json()['data']
    assert saved == result
    assert saved['knowledge_hash']


def test_model_fabricated_numbers_are_rejected(setup):
    with patch.object(local_agents.llm, 'is_configured', return_value=True), patch.object(local_agents.llm, 'call_llm_raw', return_value={}), patch.object(local_agents.llm, 'extract_text_from_response', return_value='{"quotes":[{"id":"power","text":"按住电源键十秒复位"}]}'):
        result = local_agents.run('电源键', 'one')
    assert result['fallback_reason'] == 'ungrounded_model_output'
    assert '十秒' not in result['answer']
    assert any(row['status'] == 'rejected' for row in result['trace'])


def test_valid_quote_keeps_full_safety_context(setup):
    with patch.object(local_agents.llm, 'is_configured', return_value=True), patch.object(local_agents.llm, 'call_llm_raw', return_value={}), patch.object(local_agents.llm, 'extract_text_from_response', return_value='{"quotes":[{"id":"power","text":"按下电源键开启设备"}]}'):
        result = local_agents.run('电源键', 'one')
    assert result['fallback_reason'] is None
    assert '清洁前断开电源' in result['answer']


def test_model_failure_and_unknown_questions_are_explicit(setup):
    with patch.object(local_agents.llm, 'is_configured', return_value=True), patch.object(local_agents.llm, 'call_llm_raw', return_value=None):
        result = local_agents.run('电源键', 'one')
    assert result['fallback_reason'] == 'model_unavailable'
    missing = local_agents.run('火星轨道', 'one', use_model=False)
    assert missing['status'] == 'needs_input' and not missing['citations']


def test_unknown_barcode_does_not_reuse_another_devices_manual(setup):
    result = local_agents.run('电源键', 'one', barcode='unknown-code', use_model=False)
    assert result['manual_id'] == '' and not result['citations']
    assert any(row['step'] == 'lookupDeviceByBarcode' and row['status'] == 'failed' for row in result['trace'])


def test_vision_failure_does_not_claim_identity_or_store_image(setup):
    client, root = setup
    result = client.post('/v2/agent/run', json={'query': '电源键', 'manual_id': 'one', 'image_b64': 'bad-image', 'point_x': .5, 'point_y': .5, 'use_model': False}).json()['data']
    assert result['vision'] is None
    assert any('未验证画面' in warning for warning in result['warnings'])
    assert 'bad-image' not in (root/'agent_runs'/f"{result['local_run_id']}.json").read_text(encoding='utf-8')


def test_vision_requires_point_and_rejects_invalid_coordinates(setup):
    client, _ = setup
    response = client.post('/v2/agent/run', json={'query': '识别', 'image_b64': 'image', 'point_x': -1})
    assert response.status_code == 422
    response = client.post('/v2/agent/run', json={'query': '识别', 'image_b64': 'image', 'use_model': False}).json()['data']
    assert any('未执行视觉分割' in warning for warning in response['warnings'])
    assert not any(step['step'] == 'segmentRegion' for step in response['trace'])
