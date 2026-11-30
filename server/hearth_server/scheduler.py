"""Background reminder scheduler thread that dispatches due reminders via Pusher."""

from __future__ import annotations

import uuid

import logging
import threading

from .service import next_occurrence
from .db import Database, utc_now_iso
from .pusher import PushMessage, Pusher

LOGGER = logging.getLogger(__name__)


class ReminderScheduler:
    """Polls SQLite for due scheduled reminders and delivers push notifications."""

    def __init__(
        self,
        db: Database,
        pusher: Pusher,
        poll_interval: float = 5.0,
    ) -> None:
        self._db = db
        self._pusher = pusher
        self._poll_interval = poll_interval
        self._stop_event = threading.Event()
        self._thread: threading.Thread | None = None

    def start(self) -> None:
        if self._thread is not None and self._thread.is_alive():
            return
        self._stop_event.clear()
        self._thread = threading.Thread(
            target=self._loop,
            name="hearth-reminder-scheduler",
            daemon=True,
        )
        self._thread.start()

    def stop(self, timeout: float = 2.0) -> None:
        self._stop_event.set()
        if self._thread is not None:
            self._thread.join(timeout=timeout)
            self._thread = None

    def _loop(self) -> None:
        while not self._stop_event.is_set():
            try:
                self.run_once()
            except Exception:  # pragma: no cover - defensive background guard
                LOGGER.exception("Reminder scheduler tick failed")
            self._stop_event.wait(self._poll_interval)

    def run_once(self) -> int:
        """Process all currently due reminders once. Returns count dispatched."""
        now = utc_now_iso()
        with self._db.transaction() as conn:
            due_rows = conn.execute(
                """
                SELECT r.id, r.device_id, r.title, r.body, r.due_at, r.repeat, d.push_token
                FROM reminders r
                LEFT JOIN devices d ON d.id = r.device_id
                WHERE r.status = 'scheduled' AND r.due_at <= ?
                ORDER BY r.due_at ASC
                """,
                (now,),
            ).fetchall()

        dispatched = 0
        for row in due_rows:
            push_token = row["push_token"] or ""
            delivered = True
            if push_token:
                delivered = self._pusher.send(
                    PushMessage(
                        device_id=row["device_id"],
                        push_token=push_token,
                        title=row["title"],
                        body=row["body"],
                        data={"reminder_id": row["id"], "type": "reminder"},
                    )
                )
            from .extras import record_run
            with self._db.transaction() as conn:
                record_run(conn, row["id"], row["title"], delivered, "push" if push_token else "in_app")
            if delivered:
                with self._db.transaction() as conn:
                    conn.execute(
                        "UPDATE reminders SET status = 'sent', sent_at = ? WHERE id = ? AND status = 'scheduled'",
                        (utc_now_iso(), row["id"]),
                    )
                    nxt = next_occurrence(row["due_at"], row["repeat"], utc_now_iso())
                    if nxt:
                        conn.execute(
                            "INSERT INTO reminders (id, device_id, title, body, due_at, status, created_at, sent_at, repeat) "
                            "VALUES (?, ?, ?, ?, ?, 'scheduled', ?, NULL, ?)",
                            (f"rem_{uuid.uuid4().hex[:12]}", row["device_id"], row["title"], row["body"], nxt,
                             utc_now_iso(), row["repeat"]),
                        )
                dispatched += 1
        return dispatched
