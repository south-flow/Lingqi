import json
import os
import tempfile
from pathlib import Path
from unittest.mock import patch

import pytest
from fastapi import FastAPI
from fastapi.testclient import TestClient
from techroute_backend.services import agentarts, storage
from techroute_backend.routers import manual, agent


def event(kind, data=None):
    return ('data: ' + json.dumps({'event': kind, 'data': data or {}}) + '\n').encode()


def test_only_completed_workflow_is_answer_not_reasoning_or_partial_tokens():
    result = agentarts.parse_events([
        event('message', {'reasoning_content': 'private', 'text': 'partial'}),
        event('workflow_finished', {'status': {'code': 1, 'desc': 'succeeded'},
              'outputs': {'responseContent': '按下定时键'}, 'execution_id': 'exec1'})])
    assert result == {'answer': '按下定时键', 'execution_id': 'exec1'}


@pytest.mark.parametrize('lines', [
    [event('message', {'text': 'partial'})],
    [event('error')], [event('node_wait')], [b'data: bad-json'], [b'data: []'],
    [event('workflow_finished', {'status': {'code': 1, 'desc': 'waiting'}})],
    [event('workflow_finished', {'status': {'code': 2, 'desc': 'failed'}, 'outputs': {'responseContent': 'bad'}})],
    [event('workflow_finished', {'status': {'code': 1, 'desc': 'succeeded'}, 'outputs': {'responseContent': ''}})],
    [b'x' * 2_000_001],
])
def test_stream_failure_never_becomes_success(lines):
    with pytest.raises(agentarts.AgentArtsError):
        agentarts.parse_events(lines)


def test_missing_config_never_contacts_network():
    with patch.dict(os.environ, {'AGENTARTS_INVOKE_URL': '', 'AGENTARTS_API_KEY': ''}):
        with pytest.raises(agentarts.AgentArtsError, match='not_configured'):
            agentarts.invoke('query', 'manual', '')


def test_cloud_failure_does_not_silently_call_another_provider():
    app = FastAPI()
    app.include_router(manual.router)
    app.include_router(agent.router)
    with tempfile.TemporaryDirectory() as tmp, patch.object(storage, 'QA_DIR', Path(tmp)), patch.dict(os.environ, {'TECHROUTE_QA_PROVIDER': 'agentarts', 'AGENTARTS_TOOL_KEY': 'test-secret'}), TestClient(app) as client:
        storage.save_json(Path(tmp) / 'test.json', {'chunks': [{'id': 'timer', 'control': '定时键', 'text': '按下定时键调整预约时间'}]})
        payload = {'manual_id': 'test', 'query': '怎么调整预约时间'}
        with patch.object(agentarts, 'invoke', side_effect=agentarts.AgentArtsError('agentarts_unavailable')), patch.object(manual.llm_service, 'call_llm_raw', side_effect=AssertionError('wrong provider')):
            result = client.post('/v2/manual/rag/query', json=payload)
            assert result.status_code == 503
            assert not result.json()['success']
        assert client.post('/v2/agent/tools/retrieve', json=payload).status_code == 401
        evidence = client.post('/v2/agent/tools/retrieve', json=payload, headers={'X-Tool-Key': 'test-secret'}).json()['data']
        assert evidence['evidence'][0]['id'] == 'timer'
        assert 'test-secret' not in json.dumps(evidence)


def test_unknown_barcode_never_generates_controls():
    app = FastAPI()
    app.include_router(manual.router)
    with tempfile.TemporaryDirectory() as tmp, patch.object(storage, 'MANUAL_DIR', Path(tmp)), TestClient(app) as client:
        result = client.post('/v2/manual/lookup_barcode', json={'raw_value': 'unknown-acceptance-device'})
        assert result.status_code == 404
        assert list(Path(tmp).glob('*.json')) == []


def test_plain_text_does_not_invent_page_numbers_or_leave_action_prefix():
    result = manual.parse_manual_text_locally('测试设备', '按下定时键调整预约时间。')
    assert result['controls'][0]['control'] == '定时键'
    assert result['controls'][0]['page_no'] == 0
    assert result['page_count'] == 0


def test_adjacent_controls_do_not_inherit_each_others_steps():
    result = manual.parse_manual_text_locally('测试设备', '按下电源键开启设备。按下定时键调整预约时间。')
    assert result['controls'][0]['steps'] == ['按下电源键开启设备']
    found = manual.search_chunks(manual.build_retrieval_chunks(result), '如何调整预约时间')
    assert found[0]['control'] == '定时键'


def test_unreadable_image_is_not_reported_as_parsed_manual():
    app = FastAPI()
    app.include_router(manual.router)
    with TestClient(app) as client, patch.object(manual.llm_service, 'is_configured', return_value=False):
        result = client.post('/v1/manual/structured/analyze', json={'display_name': 'unknown', 'mime_type': 'image/png'})
        assert result.status_code == 503
