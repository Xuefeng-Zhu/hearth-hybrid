"""End-to-end HTTP tests for the Hearth Hybrid Sprite server."""

from __future__ import annotations

import http.client
import json
import tempfile
import threading
import time
import unittest
from datetime import datetime, timedelta, timezone
from pathlib import Path

from hearth_server.app import create_server
from hearth_server.pusher import FakePusher


class TestServerAPI(unittest.TestCase):
    def setUp(self) -> None:
        self._tmpdir = tempfile.TemporaryDirectory()
        self.db_path = Path(self._tmpdir.name) / "test.db"
        self.pusher = FakePusher()
        self.server = create_server(
            host="127.0.0.1",
            port=0,
            db_path=self.db_path,
            pusher=self.pusher,
            poll_interval=0.05,
            start_scheduler=True,
        )
        self.port = self.server.server_address[1]
        self._thread = threading.Thread(target=self.server.serve_forever, daemon=True)
        self._thread.start()

    def tearDown(self) -> None:
        self.server.shutdown()
        self.server.server_close()
        self._thread.join(timeout=2.0)
        self._tmpdir.cleanup()

    def _request(
        self,
        method: str,
        path: str,
        body: dict | None = None,
        token: str | None = None,
    ) -> tuple[int, dict]:
        data = json.dumps(body).encode("utf-8") if body is not None else None
        headers = {"Content-Type": "application/json"}
        if token:
            headers["Authorization"] = f"Bearer {token}"
        conn = http.client.HTTPConnection("127.0.0.1", self.port, timeout=5)
        try:
            conn.request(method, path, body=data, headers=headers)
            resp = conn.getresponse()
            raw = resp.read().decode("utf-8")
            return resp.status, json.loads(raw) if raw else {}
        finally:
            conn.close()

    def _register_device(
        self,
        platform: str = "android",
        push_token: str = "fcm_test_token_123",
    ) -> tuple[str, str]:
        status, data = self._request(
            "POST",
            "/v1/devices",
            {"platform": platform, "push_token": push_token, "label": "Test Phone"},
        )
        self.assertEqual(status, 201)
        return data["device_id"], data["token"]

    def test_healthz_and_auth_enforcement(self) -> None:
        status, body = self._request("GET", "/healthz")
        self.assertEqual(status, 200)
        self.assertEqual(body, {"status": "ok"})

        status, _ = self._request("GET", "/v1/memory")
        self.assertEqual(status, 401)

        status, _ = self._request("GET", "/v1/memory", token="invalid-secret")
        self.assertEqual(status, 401)

    def test_memory_rejects_private_and_supports_timeline_undo(self) -> None:
        _, token = self._register_device(platform="web")

        status, err = self._request(
            "PUT",
            "/v1/memory",
            {"key": "ssn", "value": "123-45-6789", "private": True},
            token=token,
        )
        self.assertEqual(status, 400)
        self.assertIn("Private", err["error"])

        status, created = self._request(
            "PUT",
            "/v1/memory",
            {"key": "soccer_practice", "value": "Tuesdays at 5pm", "tags": ["kids"]},
            token=token,
        )
        self.assertEqual(status, 200)
        chk_create = created["checkpoint_id"]

        status, updated = self._request(
            "PUT",
            "/v1/memory",
            {"key": "soccer_practice", "value": "Wednesdays at 6pm", "tags": ["kids", "updated"]},
            token=token,
        )
        self.assertEqual(status, 200)
        chk_update = updated["checkpoint_id"]

        status, timeline = self._request("GET", "/v1/timeline", token=token)
        self.assertEqual(status, 200)
        self.assertEqual(len(timeline["events"]), 2)
        self.assertEqual(timeline["events"][0]["id"], chk_update)

        # Undo update -> restores Tuesdays at 5pm
        status, undo_res = self._request("POST", f"/v1/timeline/{chk_update}/undo", token=token)
        self.assertEqual(status, 200)
        self.assertEqual(undo_res["status"], "undone")

        status, mem = self._request("GET", "/v1/memory", token=token)
        self.assertEqual(status, 200)
        self.assertEqual(mem["notes"][0]["value"], "Tuesdays at 5pm")

        # Double undo -> 409 Conflict
        status, _ = self._request("POST", f"/v1/timeline/{chk_update}/undo", token=token)
        self.assertEqual(status, 409)

        # Undo create -> removes the note
        status, _ = self._request("POST", f"/v1/timeline/{chk_create}/undo", token=token)
        self.assertEqual(status, 200)
        status, mem = self._request("GET", "/v1/memory", token=token)
        self.assertEqual(mem["notes"], [])

    def test_reminder_scheduler_dispatches_push_and_undo_cancels(self) -> None:
        device_id, token = self._register_device(platform="ios", push_token="apns_via_fcm_tok")
        due_past = (datetime.now(timezone.utc) - timedelta(seconds=2)).strftime("%Y-%m-%dT%H:%M:%SZ")
        due_future = (datetime.now(timezone.utc) + timedelta(hours=2)).strftime("%Y-%m-%dT%H:%M:%SZ")

        status, due_res = self._request(
            "POST",
            "/v1/reminders",
            {"title": "Pick up inhaler", "body": "Pharmacy closes at 7pm", "due_at": due_past},
            token=token,
        )
        self.assertEqual(status, 201)

        status, future_res = self._request(
            "POST",
            "/v1/reminders",
            {"title": "Pack lunches", "body": "No peanuts", "due_at": due_future},
            token=token,
        )
        self.assertEqual(status, 201)

        # Wait briefly for background scheduler thread to dispatch the due reminder.
        deadline = time.monotonic() + 2.0
        while len(self.pusher.sent) == 0 and time.monotonic() < deadline:
            time.sleep(0.05)

        self.assertEqual(len(self.pusher.sent), 1)
        pushed = self.pusher.sent[0]
        self.assertEqual(pushed.device_id, device_id)
        self.assertEqual(pushed.push_token, "apns_via_fcm_tok")
        self.assertEqual(pushed.title, "Pick up inhaler")
        self.assertEqual(pushed.data["reminder_id"], due_res["reminder"]["id"])

        # Undo future reminder -> status becomes cancelled
        status, _ = self._request(
            "POST",
            f"/v1/timeline/{future_res['checkpoint_id']}/undo",
            token=token,
        )
        self.assertEqual(status, 200)

        status, cancelled = self._request("GET", "/v1/reminders?status=cancelled", token=token)
        self.assertEqual(status, 200)
        self.assertEqual(len(cancelled["reminders"]), 1)
        self.assertEqual(cancelled["reminders"][0]["id"], future_res["reminder"]["id"])

    def test_route_log_and_stats(self) -> None:
        _, token = self._register_device(platform="web")
        events = [
            {
                "platform": "web",
                "intended_route": "local",
                "actual_side": "on_device",
                "tokens_local": 120,
                "tokens_cloud": 0,
                "latency_ms": 80,
            },
            {
                "platform": "android",
                "intended_route": "redact_then_cloud",
                "actual_side": "redacted_cloud",
                "tokens_local": 90,
                "tokens_cloud": 240,
                "latency_ms": 420,
            },
            {
                "platform": "ios",
                "intended_route": "cloud",
                "actual_side": "cloud",
                "tokens_local": 0,
                "tokens_cloud": 300,
                "latency_ms": 400,
            },
        ]
        for ev in events:
            status, _ = self._request("POST", "/v1/route-log", ev, token=token)
            self.assertEqual(status, 201)

        status, stats = self._request("GET", "/v1/route-log", token=token)
        self.assertEqual(status, 200)
        self.assertEqual(stats["total_requests"], 3)
        self.assertEqual(stats["tokens_kept_local"], 210)
        self.assertEqual(stats["tokens_sent_cloud"], 540)
        self.assertEqual(stats["avg_latency_ms"], 300.0)
        self.assertEqual(stats["by_actual_side"]["on_device"], 1)
        self.assertEqual(stats["by_actual_side"]["redacted_cloud"], 1)
        self.assertEqual(stats["by_platform"]["ios"], 1)


if __name__ == "__main__":
    unittest.main()
