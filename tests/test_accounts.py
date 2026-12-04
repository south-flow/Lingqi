import hashlib
import sqlite3
import time

import pytest
from fastapi import FastAPI, WebSocket
from fastapi.testclient import TestClient
from starlette.websockets import WebSocketDisconnect
from techroute_backend.routers.auth import router
from techroute_backend.services import accounts, storage
from techroute_backend.services.access_control import AccessTokenMiddleware

@pytest.fixture
def client(tmp_path, monkeypatch):
    monkeypatch.setattr(storage, 'DATA_ROOT', tmp_path)
    monkeypatch.setenv('TECHROUTE_REQUIRE_USER_AUTH', '1')
    monkeypatch.setenv('TECHROUTE_ACCESS_TOKEN', 'legacy-shared-key')
    app = FastAPI()
    app.add_middleware(AccessTokenMiddleware)
    app.include_router(router)
    @app.get('/private')
    def private(): return {'ok': True}
    @app.get('/health/live')
    def live(): return {'status': 'ok'}
    @app.websocket('/stream')
    async def stream(ws: WebSocket):
        await ws.accept(); await ws.send_text('authenticated'); await ws.close()
    @app.websocket('/echo')
    async def echo(ws: WebSocket):
        await ws.accept()
        try:
            while True:
                await ws.send_text(await ws.receive_text())
        except WebSocketDisconnect:
            pass
    with TestClient(app) as client:
        yield client

CREDS = {'username': 'member_one', 'password': '独立测试密码123456'}

def signup(client):
    assert client.post('/v2/auth/register', json=CREDS).status_code == 200
    response = client.post('/v2/auth/login', json=CREDS)
    assert response.status_code == 200
    return response.json()['data']

def test_real_registration_login_and_hash_storage(client):
    session = signup(client)
    token = session['access_token']
    with accounts.connect() as db:
        user = db.execute('select * from users').fetchone()
        stored = db.execute('select * from sessions').fetchone()
        assert user['password_hash'] != CREDS['password']
        assert user['password_hash'] == accounts.password_hash(CREDS['password'], user['salt'])
        assert stored['token_hash'] == hashlib.sha256(token.encode()).hexdigest()
        assert stored['token_hash'] != token
    # New DB connections still resolve the registered account/session.
    assert accounts.user_for_token(token)['username'] == CREDS['username']
    headers = {'Authorization': 'Bearer ' + token}
    assert client.get('/v2/auth/me', headers=headers).json()['data']['id'] == session['user']['id']
    assert client.get('/private', headers=headers).status_code == 200

def test_wrong_password_and_unknown_username_never_get_token(client):
    signup(client)
    for payload in [dict(CREDS, password='incorrect-password'), dict(CREDS, username='missing_user')]:
        response = client.post('/v2/auth/login', json=payload)
        assert response.status_code == 401
        assert 'access_token' not in response.text
        assert CREDS['password'] not in response.text

def test_duplicate_case_normalized_and_invalid_registration(client):
    signup(client)
    assert client.post('/v2/auth/register', json=dict(CREDS, username='MEMBER_ONE')).status_code == 409
    for user, pw in [('x', 'valid-password'), ('bad/name', 'valid-password'), ('ok_user', '123'), ('ok_user', ' ' * 12)]:
        assert client.post('/v2/auth/register', json={'username': user, 'password': pw}).status_code == 422

def test_logout_revokes_only_current_session(client):
    first = signup(client)
    second = client.post('/v2/auth/login', json=CREDS).json()['data']
    headers = {'Authorization': 'Bearer ' + first['access_token']}
    assert client.post('/v2/auth/logout', headers=headers).status_code == 200
    assert client.get('/private', headers=headers).status_code == 401
    assert accounts.user_for_token(second['access_token']) is not None

def test_expired_session_and_shared_key_cannot_bypass_login(client):
    session = signup(client)
    with accounts.connect() as db:
        db.execute('UPDATE sessions SET expires_at=?', (int(time.time()) - 1,))
    for token in ['', session['access_token'], 'legacy-shared-key', 'forged-token']:
        assert client.get('/private', headers={'Authorization': 'Bearer ' + token}).status_code == 401
    assert client.get('/health/live').status_code == 200

def test_websocket_needs_account_session(client):
    session = signup(client)
    with pytest.raises(WebSocketDisconnect):
        with client.websocket_connect('/stream'): pass
    with client.websocket_connect('/stream', headers={'Authorization': 'Bearer ' + session['access_token']}) as ws:
        assert ws.receive_text() == 'authenticated'

def test_login_attempts_are_limited(client):
    signup(client)
    payload = dict(CREDS, password='wrong-password')
    for _ in range(8):
        assert client.post('/v2/auth/login', json=payload).status_code == 401
    assert client.post('/v2/auth/login', json=payload).status_code == 429

def test_auth_request_size_is_bounded(client):
    assert client.post('/v2/auth/login', content=b'x' * 5000).status_code == 413

def test_logout_revokes_already_connected_websocket(client):
    session = signup(client)
    headers = {'Authorization': 'Bearer ' + session['access_token']}
    with client.websocket_connect('/echo', headers=headers) as ws:
        ws.send_text('first'); assert ws.receive_text() == 'first'
        assert client.post('/v2/auth/logout', headers=headers).status_code == 200
        ws.send_text('after logout')
        with pytest.raises(WebSocketDisconnect): ws.receive_text()
