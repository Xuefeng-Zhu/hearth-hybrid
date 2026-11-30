"""Hearth parity extras: chat threads, custom skills, goals, reminder runs.

Plain storage only. The Sprite never calls a model; thread summaries are
written by the client app and stored here as text.
"""

from __future__ import annotations

import json
import uuid
from typing import Any

from .db import Database, utc_now_iso
from .service import ApiError

EXTRAS_SCHEMA = """
CREATE TABLE IF NOT EXISTS threads (
    id TEXT PRIMARY KEY,
    title TEXT NOT NULL,
    summary TEXT NOT NULL DEFAULT '',
    pinned INTEGER NOT NULL DEFAULT 0,
    deleted INTEGER NOT NULL DEFAULT 0,
    created_at TEXT NOT NULL,
    updated_at TEXT NOT NULL
);
CREATE TABLE IF NOT EXISTS thread_messages (
    id TEXT PRIMARY KEY,
    thread_id TEXT NOT NULL,
    role TEXT NOT NULL,
    content TEXT NOT NULL,
    meta_json TEXT NOT NULL DEFAULT '{}',
    created_at TEXT NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_thread_messages ON thread_messages (thread_id, created_at);
CREATE TABLE IF NOT EXISTS user_skills (
    id TEXT PRIMARY KEY,
    name TEXT NOT NULL,
    description TEXT NOT NULL DEFAULT '',
    markdown TEXT NOT NULL,
    deleted INTEGER NOT NULL DEFAULT 0,
    created_at TEXT NOT NULL,
    updated_at TEXT NOT NULL
);
CREATE TABLE IF NOT EXISTS goals (
    id TEXT PRIMARY KEY,
    title TEXT NOT NULL,
    target_date TEXT,
    progress INTEGER NOT NULL DEFAULT 0,
    notes TEXT NOT NULL DEFAULT '',
    done INTEGER NOT NULL DEFAULT 0,
    deleted INTEGER NOT NULL DEFAULT 0,
    created_at TEXT NOT NULL,
    updated_at TEXT NOT NULL
);
CREATE TABLE IF NOT EXISTS reminder_runs (
    id TEXT PRIMARY KEY,
    reminder_id TEXT NOT NULL,
    title TEXT NOT NULL,
    fired_at TEXT NOT NULL,
    delivered INTEGER NOT NULL,
    channel TEXT NOT NULL DEFAULT 'push'
);
"""

MEMORY_KINDS = ("note", "profile", "person", "place", "topic", "daily")
ROLES = ("user", "assistant")


def ensure_schema(db: Database) -> None:
    with db.transaction() as conn:
        conn.executescript(EXTRAS_SCHEMA)
        cols = {r[1] for r in conn.execute("PRAGMA table_info(memory_notes)")}
        if "kind" not in cols:
            conn.execute("ALTER TABLE memory_notes ADD COLUMN kind TEXT NOT NULL DEFAULT 'note'")


def _str(payload: dict[str, Any], key: str, *, required: bool = False, limit: int = 20000, default: str = "") -> str:
    value = payload.get(key, default)
    if value is None:
        value = default
    if not isinstance(value, str):
        raise ApiError(400, f"{key} must be a string")
    value = value.strip() if key in {"title", "name"} else value
    if required and not value.strip():
        raise ApiError(400, f"{key} must be a non-empty string")
    if len(value) > limit:
        raise ApiError(400, f"{key} is too long (max {limit})")
    return value


def _timeline(conn: Any, device_id: str, action: str, entity_type: str, entity_id: str, summary: str,
              before: dict[str, Any] | None) -> str:
    chk = f"chk_{uuid.uuid4().hex[:12]}"
    conn.execute(
        "INSERT INTO timeline_events (id, device_id, action, entity_type, entity_id, summary, before_state_json, undone, created_at) "
        "VALUES (?, ?, ?, ?, ?, ?, ?, 0, ?)",
        (chk, device_id, action, entity_type, entity_id, summary[:300],
         json.dumps(before) if before is not None else None, utc_now_iso()),
    )
    return chk


class ExtrasService:
    def __init__(self, db: Database) -> None:
        self._db = db
        ensure_schema(db)

    # ---- threads ---------------------------------------------------------
    def list_threads(self) -> list[dict[str, Any]]:
        with self._db.transaction() as conn:
            rows = conn.execute(
                "SELECT t.*, (SELECT COUNT(*) FROM thread_messages m WHERE m.thread_id = t.id) AS message_count "
                "FROM threads t WHERE deleted = 0 ORDER BY pinned DESC, updated_at DESC"
            ).fetchall()
        return [self._thread(r) for r in rows]

    @staticmethod
    def _thread(r: Any) -> dict[str, Any]:
        d = dict(r)
        d["pinned"] = bool(d.get("pinned"))
        d.pop("deleted", None)
        return d

    def _get_thread(self, conn: Any, thread_id: str) -> Any:
        row = conn.execute("SELECT * FROM threads WHERE id = ? AND deleted = 0", (thread_id,)).fetchone()
        if row is None:
            raise ApiError(404, "Thread not found")
        return row

    def create_thread(self, payload: dict[str, Any]) -> dict[str, Any]:
        title = _str(payload, "title", limit=120, default="New chat") or "New chat"
        now = utc_now_iso()
        tid = f"thr_{uuid.uuid4().hex[:12]}"
        with self._db.transaction() as conn:
            conn.execute("INSERT INTO threads (id, title, summary, pinned, deleted, created_at, updated_at) "
                         "VALUES (?, ?, '', 0, 0, ?, ?)", (tid, title, now, now))
            row = self._get_thread(conn, tid)
        return {"thread": {**self._thread(row), "message_count": 0}}

    def update_thread(self, thread_id: str, payload: dict[str, Any]) -> dict[str, Any]:
        with self._db.transaction() as conn:
            row = self._get_thread(conn, thread_id)
            title = _str(payload, "title", limit=120, default=row["title"]) or row["title"]
            summary = _str(payload, "summary", limit=4000, default=row["summary"])
            pinned = payload.get("pinned", bool(row["pinned"]))
            if not isinstance(pinned, bool):
                raise ApiError(400, "pinned must be a boolean")
            conn.execute("UPDATE threads SET title = ?, summary = ?, pinned = ?, updated_at = ? WHERE id = ?",
                         (title, summary, int(pinned), utc_now_iso(), thread_id))
            row = self._get_thread(conn, thread_id)
        return {"thread": self._thread(row)}

    def delete_thread(self, device_id: str, thread_id: str) -> dict[str, Any]:
        with self._db.transaction() as conn:
            row = self._get_thread(conn, thread_id)
            conn.execute("UPDATE threads SET deleted = 1, updated_at = ? WHERE id = ?", (utc_now_iso(), thread_id))
            chk = _timeline(conn, device_id, "thread.delete", "thread", thread_id,
                            f"thread.delete: {row['title']}", {"deleted": 0})
        return {"deleted": True, "checkpoint_id": chk}

    def list_messages(self, thread_id: str, limit: int = 200) -> dict[str, Any]:
        with self._db.transaction() as conn:
            row = self._get_thread(conn, thread_id)
            rows = conn.execute(
                "SELECT id, thread_id, role, content, meta_json, created_at FROM (SELECT rowid AS rn, * FROM thread_messages "
                "WHERE thread_id = ? ORDER BY created_at DESC, rowid DESC LIMIT ?) ORDER BY created_at ASC, rn ASC", (thread_id, max(1, min(limit, 500)))).fetchall()
        msgs = []
        for m in rows:
            d = dict(m)
            d["meta"] = json.loads(d.pop("meta_json") or "{}")
            msgs.append(d)
        return {"thread": self._thread(row), "messages": msgs}

    def add_message(self, thread_id: str, payload: dict[str, Any]) -> dict[str, Any]:
        role = payload.get("role")
        if role not in ROLES:
            raise ApiError(400, "role must be user or assistant")
        content = _str(payload, "content", required=True, limit=40000)
        meta = payload.get("meta") or {}
        if not isinstance(meta, dict):
            raise ApiError(400, "meta must be an object")
        meta_json = json.dumps(meta)
        if len(meta_json) > 20000:
            raise ApiError(400, "meta is too large")
        now = utc_now_iso()
        mid = f"msg_{uuid.uuid4().hex[:12]}"
        with self._db.transaction() as conn:
            row = self._get_thread(conn, thread_id)
            conn.execute("INSERT INTO thread_messages (id, thread_id, role, content, meta_json, created_at) "
                         "VALUES (?, ?, ?, ?, ?, ?)", (mid, thread_id, role, content, meta_json, now))
            title = row["title"]
            if role == "user" and title == "New chat":
                title = " ".join(content.split())[:60] or title
            conn.execute("UPDATE threads SET title = ?, updated_at = ? WHERE id = ?", (title, now, thread_id))
        return {"message": {"id": mid, "thread_id": thread_id, "role": role, "content": content,
                            "meta": meta, "created_at": now}}

    def search_messages(self, q: str, limit: int = 30) -> dict[str, Any]:
        q = (q or "").strip()
        if not q:
            return {"results": []}
        like = "%" + q.replace("%", "\\%").replace("_", "\\_") + "%"
        with self._db.transaction() as conn:
            rows = conn.execute(
                "SELECT m.id, m.thread_id, m.role, m.content, m.created_at, t.title FROM thread_messages m "
                "JOIN threads t ON t.id = m.thread_id WHERE t.deleted = 0 AND m.content LIKE ? ESCAPE '\\' "
                "ORDER BY m.created_at DESC LIMIT ?", (like, max(1, min(limit, 100)))).fetchall()
        out = []
        for r in rows:
            text = r["content"]
            i = text.lower().find(q.lower())
            start = max(0, i - 60)
            out.append({"message_id": r["id"], "thread_id": r["thread_id"], "thread_title": r["title"],
                        "role": r["role"], "created_at": r["created_at"],
                        "snippet": ("…" if start else "") + text[start:start + 180]})
        return {"results": out}

    # ---- skills ----------------------------------------------------------
    def list_user_skills(self) -> list[dict[str, Any]]:
        with self._db.transaction() as conn:
            rows = conn.execute("SELECT id, name, description, markdown, created_at, updated_at FROM user_skills "
                                "WHERE deleted = 0 ORDER BY updated_at DESC").fetchall()
        return [{**dict(r), "title": r["name"], "prompt": r["markdown"], "icon": "skill", "builtin": False} for r in rows]

    def save_skill(self, device_id: str, payload: dict[str, Any], skill_id: str | None = None) -> dict[str, Any]:
        payload = {**payload}
        payload.setdefault("name", payload.get("title"))
        payload.setdefault("markdown", payload.get("prompt"))
        name = _str(payload, "name", required=True, limit=80)
        description = _str(payload, "description", limit=300)
        markdown = _str(payload, "markdown", required=True, limit=20000)
        now = utc_now_iso()
        with self._db.transaction() as conn:
            if skill_id is None:
                skill_id = f"skl_{uuid.uuid4().hex[:12]}"
                conn.execute("INSERT INTO user_skills (id, name, description, markdown, deleted, created_at, updated_at) "
                             "VALUES (?, ?, ?, ?, 0, ?, ?)", (skill_id, name, description, markdown, now, now))
                chk = _timeline(conn, device_id, "skill.create", "skill", skill_id, f"skill.create: {name}", None)
                status = 201
            else:
                row = conn.execute("SELECT * FROM user_skills WHERE id = ? AND deleted = 0", (skill_id,)).fetchone()
                if row is None:
                    raise ApiError(404, "Skill not found")
                before = {k: row[k] for k in ("name", "description", "markdown")}
                conn.execute("UPDATE user_skills SET name = ?, description = ?, markdown = ?, updated_at = ? WHERE id = ?",
                             (name, description, markdown, now, skill_id))
                chk = _timeline(conn, device_id, "skill.update", "skill", skill_id, f"skill.update: {name}", before)
                status = 200
        return {"status": status, "skill": {"id": skill_id, "name": name, "title": name, "description": description,
                                             "markdown": markdown, "prompt": markdown, "icon": "skill",
                                             "builtin": False, "updated_at": now},
                "checkpoint_id": chk}

    def delete_skill(self, device_id: str, skill_id: str) -> dict[str, Any]:
        with self._db.transaction() as conn:
            row = conn.execute("SELECT * FROM user_skills WHERE id = ? AND deleted = 0", (skill_id,)).fetchone()
            if row is None:
                raise ApiError(404, "Skill not found")
            conn.execute("UPDATE user_skills SET deleted = 1, updated_at = ? WHERE id = ?", (utc_now_iso(), skill_id))
            chk = _timeline(conn, device_id, "skill.delete", "skill", skill_id, f"skill.delete: {row['name']}",
                            {"deleted": 0})
        return {"deleted": True, "checkpoint_id": chk}

    # ---- goals -----------------------------------------------------------
    def list_goals(self) -> list[dict[str, Any]]:
        with self._db.transaction() as conn:
            rows = conn.execute("SELECT id, title, target_date, progress, notes, done, created_at, updated_at FROM goals "
                                "WHERE deleted = 0 ORDER BY done ASC, COALESCE(target_date, '9999') ASC").fetchall()
        return [{**dict(r), "done": bool(r["done"])} for r in rows]

    def save_goal(self, device_id: str, payload: dict[str, Any], goal_id: str | None = None) -> dict[str, Any]:
        now = utc_now_iso()
        with self._db.transaction() as conn:
            row = None
            if goal_id is not None:
                row = conn.execute("SELECT * FROM goals WHERE id = ? AND deleted = 0", (goal_id,)).fetchone()
                if row is None:
                    raise ApiError(404, "Goal not found")
            title = _str(payload, "title", required=row is None, limit=160, default=row["title"] if row else "")
            target = payload.get("target_date", row["target_date"] if row else None)
            if target is not None and (not isinstance(target, str) or len(target) != 10 or target[4] != "-"):
                raise ApiError(400, "target_date must be YYYY-MM-DD")
            progress = payload.get("progress", row["progress"] if row else 0)
            if not isinstance(progress, int) or isinstance(progress, bool) or not 0 <= progress <= 100:
                raise ApiError(400, "progress must be an integer 0-100")
            notes = _str(payload, "notes", limit=4000, default=row["notes"] if row else "")
            done = payload.get("done", bool(row["done"]) if row else False)
            if not isinstance(done, bool):
                raise ApiError(400, "done must be a boolean")
            if row is None:
                goal_id = f"gol_{uuid.uuid4().hex[:12]}"
                conn.execute("INSERT INTO goals (id, title, target_date, progress, notes, done, deleted, created_at, updated_at) "
                             "VALUES (?, ?, ?, ?, ?, ?, 0, ?, ?)",
                             (goal_id, title, target, progress, notes, int(done), now, now))
                chk = _timeline(conn, device_id, "goal.create", "goal", goal_id, f"goal.create: {title}", None)
                status = 201
            else:
                before = {k: row[k] for k in ("title", "target_date", "progress", "notes", "done")}
                conn.execute("UPDATE goals SET title = ?, target_date = ?, progress = ?, notes = ?, done = ?, updated_at = ? "
                             "WHERE id = ?", (title, target, progress, notes, int(done), now, goal_id))
                chk = _timeline(conn, device_id, "goal.update", "goal", goal_id, f"goal.update: {title}", before)
                status = 200
        return {"status": status, "goal": {"id": goal_id, "title": title, "target_date": target, "progress": progress,
                                           "notes": notes, "done": done, "updated_at": now}, "checkpoint_id": chk}

    def delete_goal(self, device_id: str, goal_id: str) -> dict[str, Any]:
        with self._db.transaction() as conn:
            row = conn.execute("SELECT * FROM goals WHERE id = ? AND deleted = 0", (goal_id,)).fetchone()
            if row is None:
                raise ApiError(404, "Goal not found")
            conn.execute("UPDATE goals SET deleted = 1, updated_at = ? WHERE id = ?", (utc_now_iso(), goal_id))
            chk = _timeline(conn, device_id, "goal.delete", "goal", goal_id, f"goal.delete: {row['title']}", {"deleted": 0})
        return {"deleted": True, "checkpoint_id": chk}

    # ---- reminders: runs + cancel -----------------------------------------
    def reminder_runs(self, reminder_id: str | None = None, limit: int = 50) -> list[dict[str, Any]]:
        with self._db.transaction() as conn:
            if reminder_id:
                rows = conn.execute("SELECT * FROM reminder_runs WHERE reminder_id = ? ORDER BY fired_at DESC LIMIT ?",
                                    (reminder_id, max(1, min(limit, 200)))).fetchall()
            else:
                rows = conn.execute("SELECT * FROM reminder_runs ORDER BY fired_at DESC LIMIT ?",
                                    (max(1, min(limit, 200)),)).fetchall()
        return [{**dict(r), "delivered": bool(r["delivered"])} for r in rows]

    def cancel_reminder(self, device_id: str, reminder_id: str) -> dict[str, Any]:
        with self._db.transaction() as conn:
            row = conn.execute("SELECT * FROM reminders WHERE id = ?", (reminder_id,)).fetchone()
            if row is None:
                raise ApiError(404, "Reminder not found")
            if row["status"] != "scheduled":
                raise ApiError(409, "Only scheduled reminders can be cancelled")
            conn.execute("UPDATE reminders SET status = 'cancelled' WHERE id = ?", (reminder_id,))
            chk = _timeline(conn, device_id, "reminder.cancel", "reminder_status", reminder_id,
                            f"reminder.cancel: {row['title']}", {"status": "scheduled"})
        return {"cancelled": True, "checkpoint_id": chk}


def record_run(conn: Any, reminder_id: str, title: str, delivered: bool, channel: str = "push") -> None:
    conn.execute("INSERT INTO reminder_runs (id, reminder_id, title, fired_at, delivered, channel) VALUES (?, ?, ?, ?, ?, ?)",
                 (f"run_{uuid.uuid4().hex[:12]}", reminder_id, title, utc_now_iso(), int(delivered), channel))


# Undo support for entity types added here: (table, id column, restore fn).
UNDO_TABLES = {"thread": "threads", "skill": "user_skills", "goal": "goals"}


def undo_extra(conn: Any, entity_type: str, action: str, entity_id: str, before: dict[str, Any] | None) -> bool:
    """Apply undo for extras entities. Returns True if handled."""
    if entity_type == "reminder_status":
        conn.execute("UPDATE reminders SET status = ? WHERE id = ?", ((before or {}).get("status", "scheduled"), entity_id))
        return True
    table = UNDO_TABLES.get(entity_type)
    if table is None:
        return False
    if action.endswith(".create"):
        conn.execute(f"UPDATE {table} SET deleted = 1 WHERE id = ?", (entity_id,))
    elif action.endswith(".delete"):
        conn.execute(f"UPDATE {table} SET deleted = 0 WHERE id = ?", (entity_id,))
    elif action.endswith(".update") and before:
        cols = ", ".join(f"{k} = ?" for k in before)
        conn.execute(f"UPDATE {table} SET {cols} WHERE id = ?", (*before.values(), entity_id))
    return True
