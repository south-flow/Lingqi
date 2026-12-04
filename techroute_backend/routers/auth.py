import re
from fastapi import APIRouter, Request
from pydantic import BaseModel, Field, field_validator
from ..services import accounts
from ..services.api_response import success_response, error_response

router = APIRouter(prefix='/v2/auth', tags=['accounts'])

class Credentials(BaseModel):
    username: str = Field(min_length=3, max_length=32)
    password: str = Field(min_length=10, max_length=128)

    @field_validator('username')
    @classmethod
    def normalize_username(cls, value):
        value = value.strip().lower()
        if not re.fullmatch(r'[a-z0-9_]{3,32}', value):
            raise ValueError('用户名限 3–32 位英文字母、数字或下划线')
        return value

    @field_validator('password')
    @classmethod
    def validate_password(cls, value):
        if not value.strip():
            raise ValueError('密码不能全为空格')
        return value

def token_from(request):
    value = request.headers.get('authorization', '')
    return value[7:] if value.startswith('Bearer ') else ''

def client_id(request):
    return request.client.host if request.client else 'unknown'

@router.post('/register')
def register(body: Credentials, request: Request):
    try:
        return success_response(accounts.register(body.username, body.password, client_id(request)))
    except accounts.AuthError as exc:
        return error_response(exc.status, 'registration_failed', exc.message)

@router.post('/login')
def login(body: Credentials, request: Request):
    try:
        return success_response(accounts.login(body.username, body.password, client_id(request)))
    except accounts.AuthError as exc:
        return error_response(exc.status, 'login_failed', exc.message)

@router.get('/me')
def me(request: Request):
    user = accounts.user_for_token(token_from(request))
    return success_response(user) if user else error_response(401, 'login_required', '登录已失效，请重新登录。')

@router.post('/logout')
def logout(request: Request):
    accounts.logout(token_from(request))
    return success_response({'logged_out': True})
