"""Business logic for devices, memory, reminders, timeline undo, and route logs."""

from __future__ import annotations

import json
import uuid
from datetime import datetime, timezone
from typing import Any

from .auth import generate_device_token, hash_token
from .db import Database, utc_now_iso

VALID_PLATFORMS = {"web", "android", "ios"}
VALID_ROUTES = {"local", "hybrid", "cloud", "redact_then_cloud"}
VALID_ACTUAL_SIDES = {"on_device", "cloud", "redacted_cloud", "offline_fallback"}
VALID_REMINDER_STATUSES = {"scheduled", "sent", "cancelled"}


class ApiError(Exception):
    def __init__(self, status_code: int, message: str) -> None:
        super().__init__(message)
        self.status_code = status_code
        self.message = message


REPEATS = ("none", "daily", "weekdays", "weekly", "monthly")


def next_occurrence(due_at: str, repeat: str, now: str) -> str | None:
    """Next due time strictly after `now` for a repeating reminder (UTC ISO 'Z')."""
    if repeat not in REPEATS or repeat == "none":
        return None
    from datetime import datetime, timedelta

    def parse(v: str) -> datetime:
        return datetime.fromisoformat(v.replace("Z", "+00:00"))

    due, cur = parse(due_at), parse(now)
    for _ in range(4000):
        if repeat == "daily":
            due += timedelta(days=1)
        elif repeat == "weekdays":
            due += timedelta(days=1)
            while due.weekday() >= 5:
                due += timedelta(days=1)
        elif repeat == "weekly":
            due += timedelta(weeks=1)
        else:
            month = due.month % 12 + 1
            year = due.year + (1 if due.month == 12 else 0)
            day = min(due.day, [31, 29 if year % 4 == 0 and (year % 100 or year % 400 == 0) else 28,
                                31, 30, 31, 30, 31, 31, 30, 31, 30, 31][month - 1])
            due = due.replace(year=year, month=month, day=day)
        if due > cur:
            return due.isoformat().replace("+00:00", "Z")
    return None


def _normalize_iso_utc(raw: str) -> str:
    if not isinstance(raw, str) or not raw.strip():
        raise ApiError(400, "due_at must be an ISO-8601 timestamp")
    try:
        dt = datetime.fromisoformat(raw.replace("Z", "+00:00"))
    except ValueError as exc:
        raise ApiError(400, f"Invalid ISO-8601 timestamp: {raw}") from exc
    if dt.tzinfo is None:
        dt = dt.replace(tzinfo=timezone.utc)
    return dt.astimezone(timezone.utc).replace(microsecond=0).isoformat().replace("+00:00", "Z")


class HearthService:
    def __init__(self, db: Database) -> None:
        self._db = db

    def register_device(self, payload: dict[str, Any]) -> dict[str, Any]:
        platform = payload.get("platform")
        if platform not in VALID_PLATFORMS:
            raise ApiError(400, f"platform must be one of {sorted(VALID_PLATFORMS)}")
        device_id = str(payload.get("device_id") or f"dev_{uuid.uuid4().hex[:12]}")
        push_token = payload.get("push_token")
        label = payload.get("label")
        now = utc_now_iso()
        token = generate_device_token()
        token_digest = hash_token(token)

        with self._db.transaction() as conn:
            existing = conn.execute("SELECT id FROM devices WHERE id = ?", (device_id,)).fetchone()
            if existing is not None:
                raise ApiError(409, f"device_id '{device_id}' is already registered")
            conn.execute(
                """
                INSERT INTO devices (id, platform, push_token, label, token_hash, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                """,
                (device_id, platform, push_token, label, token_digest, now, now),
            )
        return {
            "device_id": device_id,
            "token": token,
            "platform": platform,
            "created_at": now,
        }

    def list_memory(self) -> list[dict[str, Any]]:
        with self._db.transaction() as conn:
            rows = conn.execute(
                "SELECT key, value, tags_json, updated_at, kind FROM memory_notes ORDER BY key ASC"
            ).fetchall()
        return [
            {
                "key": row["key"],
                "value": row["value"],
                "tags": json.loads(row["tags_json"]),
                "updated_at": row["updated_at"],
                "kind": row["kind"],
            }
            for row in rows
        ]

    def put_memory(self, device_id: str, payload: dict[str, Any]) -> dict[str, Any]:
        if payload.get("private") is True:
            raise ApiError(400, "Private memory notes must remain on device and cannot sync")
        key = payload.get("key")
        value = payload.get("value")
        if not isinstance(key, str) or not key.strip():
            raise ApiError(400, "key must be a non-empty string")
        if not isinstance(value, str):
            raise ApiError(400, "value must be a string")
        tags = payload.get("tags", [])
        if not isinstance(tags, list) or not all(isinstance(t, str) for t in tags):
            raise ApiError(400, "tags must be a list of strings")
        from .extras import MEMORY_KINDS
        kind = payload.get("kind") or "note"
        if kind not in MEMORY_KINDS:
            raise ApiError(400, f"kind must be one of {list(MEMORY_KINDS)}")

        key = key.strip()
        now = utc_now_iso()
        checkpoint_id = f"chk_{uuid.uuid4().hex[:12]}"
        with self._db.transaction() as conn:
            prev = conn.execute(
                "SELECT key, value, tags_json, updated_at, kind FROM memory_notes WHERE key = ?",
                (key,),
            ).fetchone()
            before_state = (
                json.dumps(
                    {
                        "key": prev["key"],
                        "value": prev["value"],
                        "tags": json.loads(prev["tags_json"]),
                        "updated_at": prev["updated_at"],
                        "kind": prev["kind"],
                    }
                )
                if prev is not None
                else None
            )
            action = "memory.update" if prev is not None else "memory.create"
            conn.execute(
                """
                INSERT INTO timeline_events
                    (id, device_id, action, entity_type, entity_id, summary, before_state_json, undone, created_at)
                VALUES (?, ?, ?, 'memory', ?, ?, ?, 0, ?)
                """,
                (checkpoint_id, device_id, action, key, f"{action}: {key}", before_state, now),
            )
            conn.execute(
                """
                INSERT INTO memory_notes (key, value, tags_json, updated_at, kind)
                VALUES (?, ?, ?, ?, ?)
                ON CONFLICT(key) DO UPDATE SET
                    value = excluded.value,
                    tags_json = excluded.tags_json,
                    updated_at = excluded.updated_at,
                    kind = excluded.kind
                """,
                (key, value, json.dumps(tags), now, kind),
            )
        return {
            "note": {"key": key, "value": value, "tags": tags, "updated_at": now, "kind": kind},
            "checkpoint_id": checkpoint_id,
        }

    def create_reminder(self, device_id: str, payload: dict[str, Any]) -> dict[str, Any]:
        title = payload.get("title")
        if not isinstance(title, str) or not title.strip():
            raise ApiError(400, "title must be a non-empty string")
        body = payload.get("body", "")
        if not isinstance(body, str):
            raise ApiError(400, "body must be a string")
        due_at = _normalize_iso_utc(payload.get("due_at", ""))
        repeat = payload.get("repeat", "none") or "none"
        if repeat not in REPEATS:
            raise ApiError(400, "repeat must be one of none, daily, weekdays, weekly, monthly")
        target_device = str(payload.get("device_id") or device_id)
        reminder_id = f"rem_{uuid.uuid4().hex[:12]}"
        checkpoint_id = f"chk_{uuid.uuid4().hex[:12]}"
        now = utc_now_iso()

        with self._db.transaction() as conn:
            conn.execute(
                """
                INSERT INTO timeline_events
                    (id, device_id, action, entity_type, entity_id, summary, before_state_json, undone, created_at)
                VALUES (?, ?, 'reminder.create', 'reminder', ?, ?, NULL, 0, ?)
                """,
                (checkpoint_id, device_id, reminder_id, f"reminder.create: {title.strip()}", now),
            )
            conn.execute(
                """
                INSERT INTO reminders (id, device_id, title, body, due_at, status, created_at, sent_at, repeat)
                VALUES (?, ?, ?, ?, ?, 'scheduled', ?, NULL, ?)
                """,
                (reminder_id, target_device, title.strip(), body, due_at, now, repeat),
            )
        return {
            "reminder": {
                "id": reminder_id,
                "device_id": target_device,
                "title": title.strip(),
                "body": body,
                "due_at": due_at,
                "status": "scheduled",
                "created_at": now,
                "sent_at": None,
                "repeat": repeat,
            },
            "checkpoint_id": checkpoint_id,
        }

    def list_reminders(self, status: str | None = None) -> list[dict[str, Any]]:
        if status is not None and status not in VALID_REMINDER_STATUSES:
            raise ApiError(400, f"status must be one of {sorted(VALID_REMINDER_STATUSES)}")
        with self._db.transaction() as conn:
            if status:
                rows = conn.execute(
                    "SELECT * FROM reminders WHERE status = ? ORDER BY due_at ASC",
                    (status,),
                ).fetchall()
            else:
                rows = conn.execute("SELECT * FROM reminders ORDER BY due_at ASC").fetchall()
        return [dict(row) for row in rows]

    def list_timeline(self, limit: int = 50) -> list[dict[str, Any]]:
        safe_limit = max(1, min(limit, 200))
        with self._db.transaction() as conn:
            rows = conn.execute(
                """
                SELECT id, device_id, action, entity_type, entity_id, summary, undone, created_at
                FROM timeline_events
                ORDER BY created_at DESC, rowid DESC
                LIMIT ?
                """,
                (safe_limit,),
            ).fetchall()
        return [
            {
                "id": row["id"],
                "device_id": row["device_id"],
                "action": row["action"],
                "entity_type": row["entity_type"],
                "entity_id": row["entity_id"],
                "summary": row["summary"],
                "undone": bool(row["undone"]),
                "created_at": row["created_at"],
            }
            for row in rows
        ]

    def undo_checkpoint(self, checkpoint_id: str) -> dict[str, Any]:
        with self._db.transaction() as conn:
            row = conn.execute(
                "SELECT * FROM timeline_events WHERE id = ?",
                (checkpoint_id,),
            ).fetchone()
            if row is None:
                raise ApiError(404, f"Checkpoint '{checkpoint_id}' not found")
            if row["undone"]:
                raise ApiError(409, f"Checkpoint '{checkpoint_id}' was already undone")

            entity_type = row["entity_type"]
            entity_id = row["entity_id"]
            before_raw = row["before_state_json"]

            if entity_type == "memory":
                if before_raw is None:
                    conn.execute("DELETE FROM memory_notes WHERE key = ?", (entity_id,))
                else:
                    prev = json.loads(before_raw)
                    conn.execute(
                        """
                        INSERT INTO memory_notes (key, value, tags_json, updated_at)
                        VALUES (?, ?, ?, ?)
                        ON CONFLICT(key) DO UPDATE SET
                            value = excluded.value,
                            tags_json = excluded.tags_json,
                            updated_at = excluded.updated_at
                        """,
                        (prev["key"], prev["value"], json.dumps(prev["tags"]), prev["updated_at"]),
                    )
                    conn.execute("UPDATE memory_notes SET kind = ? WHERE key = ?", (prev.get("kind", "note"), prev["key"]))
            elif entity_type == "artifact":
                conn.execute("UPDATE artifacts SET deleted = 1 WHERE id = ?", (row["entity_id"],))
            elif entity_type == "reminder":
                if before_raw is None:
                    conn.execute(
                        "UPDATE reminders SET status = 'cancelled' WHERE id = ?",
                        (entity_id,),
                    )
                else:
                    prev = json.loads(before_raw)
                    conn.execute(
                        "UPDATE reminders SET title = ?, body = ?, due_at = ?, status = ? WHERE id = ?",
                        (prev["title"], prev["body"], prev["due_at"], prev["status"], entity_id),
                    )
            else:
                from .extras import undo_extra
                before = json.loads(before_raw) if before_raw else None
                if not undo_extra(conn, entity_type, row["action"], entity_id, before):
                    raise ApiError(400, f"Unsupported entity_type '{entity_type}'")

            conn.execute("UPDATE timeline_events SET undone = 1 WHERE id = ?", (checkpoint_id,))
        return {
            "undone_checkpoint_id": checkpoint_id,
            "entity_type": entity_type,
            "entity_id": entity_id,
            "status": "undone",
        }

    def record_route_log(self, device_id: str, payload: dict[str, Any]) -> dict[str, Any]:
        platform = payload.get("platform")
        intended_route = payload.get("intended_route")
        actual_side = payload.get("actual_side")
        if platform not in VALID_PLATFORMS:
            raise ApiError(400, f"platform must be one of {sorted(VALID_PLATFORMS)}")
        if intended_route not in VALID_ROUTES:
            raise ApiError(400, f"intended_route must be one of {sorted(VALID_ROUTES)}")
        if actual_side not in VALID_ACTUAL_SIDES:
            raise ApiError(400, f"actual_side must be one of {sorted(VALID_ACTUAL_SIDES)}")

        tokens_local = int(payload.get("tokens_local", 0))
        tokens_cloud = int(payload.get("tokens_cloud", 0))
        latency_ms = int(payload.get("latency_ms", 0))
        if tokens_local < 0 or tokens_cloud < 0 or latency_ms < 0:
            raise ApiError(400, "token counts and latency_ms must be non-negative")

        log_id = f"rlog_{uuid.uuid4().hex[:12]}"
        now = utc_now_iso()
        with self._db.transaction() as conn:
            conn.execute(
                """
                INSERT INTO route_logs
                    (id, device_id, platform, intended_route, actual_side,
                     tokens_local, tokens_cloud, latency_ms, recorded_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                """,
                (log_id, device_id, platform, intended_route, actual_side,
                 tokens_local, tokens_cloud, latency_ms, now),
            )
        return {"id": log_id, "recorded_at": now}

    def get_route_log_stats(self) -> dict[str, Any]:
        with self._db.transaction() as conn:
            totals = conn.execute(
                """
                SELECT
                    COUNT(*) AS total_requests,
                    COALESCE(SUM(tokens_local), 0) AS tokens_kept_local,
                    COALESCE(SUM(tokens_cloud), 0) AS tokens_sent_cloud,
                    COALESCE(AVG(latency_ms), 0.0) AS avg_latency_ms
                FROM route_logs
                """
            ).fetchone()
            by_side = {
                row["actual_side"]: row["cnt"]
                for row in conn.execute(
                    "SELECT actual_side, COUNT(*) AS cnt FROM route_logs GROUP BY actual_side"
                ).fetchall()
            }
            by_route = {
                row["intended_route"]: row["cnt"]
                for row in conn.execute(
                    "SELECT intended_route, COUNT(*) AS cnt FROM route_logs GROUP BY intended_route"
                ).fetchall()
            }
            by_platform = {
                row["platform"]: row["cnt"]
                for row in conn.execute(
                    "SELECT platform, COUNT(*) AS cnt FROM route_logs GROUP BY platform"
                ).fetchall()
            }
        return {
            "total_requests": totals["total_requests"],
            "by_actual_side": by_side,
            "by_intended_route": by_route,
            "by_platform": by_platform,
            "tokens_kept_local": totals["tokens_kept_local"],
            "tokens_sent_cloud": totals["tokens_sent_cloud"],
            "avg_latency_ms": round(float(totals["avg_latency_ms"]), 2),
        }


    # ---- artifacts (saved replies / documents, like Hearth Artifacts) ----
    def list_artifacts(self, limit: int = 50) -> list[dict[str, Any]]:
        with self._db.transaction() as conn:
            rows = conn.execute(
                "SELECT id, device_id, title, kind, content, created_at FROM artifacts WHERE deleted = 0 "
                "ORDER BY created_at DESC LIMIT ?", (max(1, min(limit, 200)),)).fetchall()
        return [dict(r) for r in rows]

    def create_artifact(self, device_id: str, payload: dict[str, Any]) -> dict[str, Any]:
        title = payload.get("title")
        content = payload.get("content")
        kind = payload.get("kind", "note") or "note"
        if not isinstance(title, str) or not title.strip() or len(title) > 200:
            raise ApiError(400, "title must be a non-empty string (<=200)")
        if not isinstance(content, str) or not content.strip() or len(content) > 200_000:
            raise ApiError(400, "content must be a non-empty string")
        if kind not in ("note", "plan", "list", "email", "search"):
            raise ApiError(400, "kind must be note, plan, list, email or search")
        artifact_id = f"art_{uuid.uuid4().hex[:12]}"
        checkpoint_id = f"chk_{uuid.uuid4().hex[:12]}"
        now = utc_now_iso()
        with self._db.transaction() as conn:
            conn.execute(
                "INSERT INTO timeline_events (id, device_id, action, entity_type, entity_id, summary, "
                "before_state_json, undone, created_at) VALUES (?, ?, 'artifact.create', 'artifact', ?, ?, NULL, 0, ?)",
                (checkpoint_id, device_id, artifact_id, f"artifact.create: {title.strip()}", now))
            conn.execute(
                "INSERT INTO artifacts (id, device_id, title, kind, content, deleted, created_at) "
                "VALUES (?, ?, ?, ?, ?, 0, ?)", (artifact_id, device_id, title.strip(), kind, content, now))
        return {"artifact": {"id": artifact_id, "device_id": device_id, "title": title.strip(), "kind": kind,
                             "content": content, "created_at": now}, "checkpoint_id": checkpoint_id}
