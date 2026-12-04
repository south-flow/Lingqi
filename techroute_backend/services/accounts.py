"""SQLite accounts and revocable, expiring opaque sessions for a team backend."""
import hashlib
import hmac
import secrets
import sqlite3
import threading
import time
import uuid
from contextlib import contextmanager
from . import storage

SESSION_SECONDS = 12 * 60 * 60
_hash_slots = threading.BoundedSemaphore(2)

class AuthError(Exception):
    def __init__(self, status, message):
        self.status, self.message = status, message

@contextmanager
def connect():
    db = sqlite3.connect(storage.DATA_ROOT / 'accounts.sqlite3', timeout=10)
    db.row_factory = sqlite3.Row
    db.executescript('''
    CREATE TABLE IF NOT EXISTS users(id TEXT PRIMARY KEY, username TEXT UNIQUE NOT NULL, salt TEXT NOT NULL, password_hash TEXT NOT NULL);
    CREATE TABLE IF NOT EXISTS sessions(token_hash TEXT PRIMARY KEY, user_id TEXT NOT NULL, expires_at INTEGER NOT NULL);
    CREATE TABLE IF NOT EXISTS attempts(bucket TEXT PRIMARY KEY, started_at INTEGER NOT NULL, count INTEGER NOT NULL);
    ''')
    try:
        with db:
            yield db
    finally:
        db.close()

def throttle(bucket, limit, window=900):
    now = int(time.time())
    with connect() as db:
        db.execute('BEGIN IMMEDIATE')
        db.execute('DELETE FROM attempts WHERE started_at < ?', (now - 3600,))
        row = db.execute('SELECT * FROM attempts WHERE bucket=?', (bucket,)).fetchone()
        count = row['count'] + 1 if row and now - row['started_at'] < window else 1
        start = row['started_at'] if row and now - row['started_at'] < window else now
        if count > limit:
            raise AuthError(429, '尝试次数过多，请稍后再试。')
        db.execute('INSERT OR REPLACE INTO attempts VALUES(?,?,?)', (bucket, start, count))

def password_hash(password, salt):
    if not _hash_slots.acquire(blocking=False):
        raise AuthError(429, '登录服务繁忙，请稍后再试。')
    try:
        # OWASP scrypt alternative: N=2^14, r=8, p=5 (~16 MiB per hash).
        return hashlib.scrypt(password.encode(), salt=bytes.fromhex(salt), n=2**14, r=8, p=5, maxmem=64*1024*1024).hex()
    finally:
        _hash_slots.release()

def register(username, password, client):
    throttle('register:' + client, 5, 3600)
    salt = secrets.token_hex(16)
    digest = password_hash(password, salt)
    user_id = str(uuid.uuid4())
    try:
        with connect() as db:
            db.execute('INSERT INTO users VALUES(?,?,?,?)', (user_id, username, salt, digest))
    except sqlite3.IntegrityError:
        raise AuthError(409, '该用户名已注册，请登录或更换用户名。') from None
    return {'id': user_id, 'username': username}

def login(username, password, client):
    user_bucket = 'login-user:' + hashlib.sha256(username.encode()).hexdigest()
    throttle('login-ip:' + client, 30)
    throttle(user_bucket, 8)
    with connect() as db:
        row = db.execute('SELECT * FROM users WHERE username=?', (username,)).fetchone()
    # Do the same costly hash for unknown users, avoiding a fast username probe.
    salt = row['salt'] if row else '00' * 16
    digest = password_hash(password, salt)
    if not row or not hmac.compare_digest(digest, row['password_hash']):
        raise AuthError(401, '用户名或密码错误。')
    token = secrets.token_urlsafe(32)
    expires = int(time.time()) + SESSION_SECONDS
    with connect() as db:
        db.execute('DELETE FROM sessions WHERE expires_at <= ?', (int(time.time()),))
        db.execute('INSERT INTO sessions VALUES(?,?,?)', (hashlib.sha256(token.encode()).hexdigest(), row['id'], expires))
        db.execute('DELETE FROM attempts WHERE bucket=?', (user_bucket,))
    return {'access_token': token, 'expires_at': expires, 'user': {'id': row['id'], 'username': row['username']}}

def user_for_token(token):
    if not token or len(token) > 256:
        return None
    with connect() as db:
        row = db.execute('SELECT u.id,u.username FROM sessions s JOIN users u ON u.id=s.user_id WHERE s.token_hash=? AND s.expires_at>?',
                         (hashlib.sha256(token.encode()).hexdigest(), int(time.time()))).fetchone()
    return dict(row) if row else None

def logout(token):
    with connect() as db:
        db.execute('DELETE FROM sessions WHERE token_hash=?', (hashlib.sha256(token.encode()).hexdigest(),))
