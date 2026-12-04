"""Optional shared backend credential for single-team deployment, not user accounts."""
import hmac
import os
from starlette.responses import JSONResponse
from starlette.concurrency import run_in_threadpool


class AccessTokenMiddleware:
    def __init__(self, app):
        self.app = app

    async def __call__(self, scope, receive, send):
        token = os.environ.get('TECHROUTE_ACCESS_TOKEN', '')
        public = scope.get('path') in {'/health/live', '/demo'}
        auth_entry = scope.get('path') in {'/v2/auth/register', '/v2/auth/login'}
        if auth_entry and scope['type'] == 'http':
            body = bytearray()
            while True:
                message = await receive()
                if message['type'] == 'http.disconnect':
                    return
                body.extend(message.get('body', b''))
                if len(body) > 4096:
                    await JSONResponse({'success': False, 'error': {'code': 'request_too_large', 'message': '账号请求过大。'}}, status_code=413)(scope, receive, send)
                    return
                if not message.get('more_body', False):
                    break
            original_receive = receive
            delivered = False
            async def replay():
                nonlocal delivered
                if delivered:
                    return await original_receive()
                delivered = True
                return {'type': 'http.request', 'body': bytes(body), 'more_body': False}
            receive = replay
        # These routes enforce their independent X-Tool-Key inside the handler.
        tool = scope.get('path') in {'/v2/agent/tools/retrieve', '/v2/agent/tools/barcode', '/v2/agent/tools/segment'}
        require_user = os.environ.get('TECHROUTE_REQUIRE_USER_AUTH', '0') == '1'
        if (token or require_user) and scope['type'] in {'http', 'websocket'} and not public and not tool and not auth_entry:
            headers = dict(scope.get('headers', []))
            supplied = headers.get(b'authorization', b'')
            if require_user:
                from .accounts import user_for_token
                session = supplied[7:].decode('ascii', errors='ignore') if supplied.startswith(b'Bearer ') else ''
                user = await run_in_threadpool(user_for_token, session)
                allowed = user is not None
                scope.setdefault('state', {})['account'] = user
            else:
                allowed = hmac.compare_digest(supplied, ('Bearer '+token).encode())
            if not allowed:
                if scope['type'] == 'websocket':
                    await send({'type': 'websocket.close', 'code': 1008})
                else:
                    await JSONResponse({'success': False, 'error': {'code': 'backend_unauthorized', 'message': 'Valid backend credential required.'}}, status_code=401)(scope, receive, send)
                return
            if require_user and scope['type'] == 'websocket':
                socket_receive = receive
                async def authenticated_receive():
                    message = await socket_receive()
                    if message['type'] == 'websocket.receive' and await run_in_threadpool(user_for_token, session) is None:
                        await send({'type': 'websocket.close', 'code': 1008})
                        return {'type': 'websocket.disconnect', 'code': 1008}
                    return message
                receive = authenticated_receive
        await self.app(scope, receive, send)
