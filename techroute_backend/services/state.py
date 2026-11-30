"""共享运行时状态：会话表、线程池与任务持久化。"""

import json
import sqlite3
import time
from concurrent.futures import ThreadPoolExecutor
from contextlib import closing
from threading import Lock
from typing import Dict, Optional

from ..schemas import TrackingSession
from . import storage as storage_service

TASK_TYPE_MANUAL_INGEST = "manual_ingest"
TASK_TYPE_RECONSTRUCTION = "reconstruction"

session_lock = Lock()
task_lock = Lock()
executor = ThreadPoolExecutor(max_workers=4)

sessions: Dict[str, TrackingSession] = {}
# Access these alongside sessions under session_lock. A session has one stream owner.
active_sessions: set[str] = set()
session_created_at: Dict[str, float] = {}


def prune_pending_sessions(ttl_seconds: float = 900.0) -> None:
    """Remove abandoned start requests; caller must hold session_lock."""
    cutoff = time.monotonic() - ttl_seconds
    expired = [sid for sid, created in session_created_at.items()
               if created < cutoff and sid not in active_sessions]
    for sid in expired:
        sessions.pop(sid, None)
        session_created_at.pop(sid, None)

TASK_DB_PATH = storage_service.DATA_ROOT / "tasks.sqlite3"


def now_ms() -> int:
    return int(time.time() * 1000)


def _get_conn() -> sqlite3.Connection:
    conn = sqlite3.connect(str(TASK_DB_PATH))
    conn.row_factory = sqlite3.Row
    return conn


def init_task_store() -> None:
    with closing(_get_conn()) as conn, conn:
        conn.execute(
            """
            CREATE TABLE IF NOT EXISTS tasks (
                task_id TEXT PRIMARY KEY,
                task_type TEXT NOT NULL,
                status TEXT NOT NULL,
                state TEXT NOT NULL,
                created_at INTEGER NOT NULL,
                updated_at INTEGER NOT NULL,
                payload_json TEXT NOT NULL
            )
            """
        )


def create_task(task_type: str, task_id: str, initial_payload: dict) -> dict:
    payload = dict(initial_payload)
    payload["task_id"] = task_id
    payload["updated_at"] = now_ms()
    if "created_at" not in payload:
        payload["created_at"] = payload["updated_at"]
    with task_lock, closing(_get_conn()) as conn, conn:
        conn.execute(
            """
            INSERT OR REPLACE INTO tasks(task_id, task_type, status, state, created_at, updated_at, payload_json)
            VALUES (?, ?, ?, ?, ?, ?, ?)
            """,
            (
                task_id,
                task_type,
                str(payload.get("status", "queued")),
                str(payload.get("state", "queued")),
                int(payload.get("created_at", now_ms())),
                int(payload.get("updated_at", now_ms())),
                json.dumps(payload, ensure_ascii=False),
            ),
        )
    return payload


def update_task(task_id: str, patch: dict) -> Optional[dict]:
    with task_lock:
        current = get_task(task_id)
        if current is None:
            return None
        merged = dict(current)
        merged.update(patch)
        merged["task_id"] = task_id
        merged["updated_at"] = now_ms()
        with closing(_get_conn()) as conn, conn:
            conn.execute(
                """
                UPDATE tasks
                SET status=?, state=?, updated_at=?, payload_json=?
                WHERE task_id=?
                """,
                (
                    str(merged.get("status", current.get("status", "queued"))),
                    str(merged.get("state", current.get("state", "queued"))),
                    int(merged["updated_at"]),
                    json.dumps(merged, ensure_ascii=False),
                    task_id,
                ),
            )
        return merged


def get_task(task_id: str) -> Optional[dict]:
    with closing(_get_conn()) as conn:
        row = conn.execute("SELECT payload_json FROM tasks WHERE task_id = ?", (task_id,)).fetchone()
    if row is None:
        return None
    try:
        return json.loads(row["payload_json"])
    except Exception:
        return None


def get_task_by_type(task_id: str, task_type: str) -> Optional[dict]:
    with closing(_get_conn()) as conn:
        row = conn.execute(
            "SELECT payload_json FROM tasks WHERE task_id = ? AND task_type = ?",
            (task_id, task_type),
        ).fetchone()
    if row is None:
        return None
    try:
        return json.loads(row["payload_json"])
    except Exception:
        return None
