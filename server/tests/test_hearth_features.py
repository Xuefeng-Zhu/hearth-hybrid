"""Recurring reminders, artifacts (with undo) and skills."""

from __future__ import annotations

import unittest

from hearth_server.service import next_occurrence
from test_server_api import TestServerAPI


class TestRecurrence(unittest.TestCase):
    def test_daily_and_weekdays_and_monthly(self) -> None:
        self.assertEqual(next_occurrence("2026-11-27T15:00:00Z", "daily", "2026-11-27T15:00:01Z"), "2026-11-28T15:00:00Z")
        # Fri -> Mon for weekdays
        self.assertEqual(next_occurrence("2026-11-27T15:00:00Z", "weekdays", "2026-11-27T15:00:01Z"), "2026-11-30T15:00:00Z")
        self.assertEqual(next_occurrence("2026-01-31T15:00:00Z", "monthly", "2026-01-31T15:00:01Z"), "2026-02-28T15:00:00Z")
        self.assertIsNone(next_occurrence("2026-11-27T15:00:00Z", "none", "2026-11-27T15:00:01Z"))


class TestFeatures(TestServerAPI):
    def _token(self) -> str:
        status, body = self._request("POST", "/v1/devices", {"platform": "web", "label": "t"})
        self.assertEqual(status, 201)
        return body["token"]

    def test_skills_listed(self) -> None:
        status, body = self._request("GET", "/v1/skills", token=self._token())
        self.assertEqual(status, 200)
        self.assertGreaterEqual(len(body["skills"]), 4)

    def test_artifact_create_list_undo(self) -> None:
        tok = self._token()
        status, body = self._request("POST", "/v1/artifacts", {"title": "Dinner plan", "kind": "plan", "content": "- tacos"}, token=tok)
        self.assertEqual(status, 201)
        chk = body["checkpoint_id"]
        _, listed = self._request("GET", "/v1/artifacts", token=tok)
        self.assertEqual([a["title"] for a in listed["artifacts"]], ["Dinner plan"])
        status, _ = self._request("POST", f"/v1/timeline/{chk}/undo", token=tok)
        self.assertEqual(status, 200)
        _, listed = self._request("GET", "/v1/artifacts", token=tok)
        self.assertEqual(listed["artifacts"], [])

    def test_repeat_validation(self) -> None:
        tok = self._token()
        status, _ = self._request("POST", "/v1/reminders", {"title": "x", "due_at": "2030-01-01T00:00:00Z", "repeat": "hourly"}, token=tok)
        self.assertEqual(status, 400)
        status, body = self._request("POST", "/v1/reminders", {"title": "Vitamins", "due_at": "2030-01-01T00:00:00Z", "repeat": "daily"}, token=tok)
        self.assertEqual(status, 201)
        self.assertEqual(body["reminder"]["repeat"], "daily")


del TestServerAPI

if __name__ == "__main__":
    unittest.main()


class TestRegistrationKey(unittest.TestCase):
    def test_key_required_when_set(self) -> None:
        import http.client, json, os, tempfile, threading
        from hearth_server.app import create_server
        os.environ["HEARTH_REGISTRATION_KEY"] = "k-test"
        try:
            with tempfile.TemporaryDirectory() as d:
                srv = create_server(host="127.0.0.1", port=0, db_path=f"{d}/t.db", start_scheduler=False)
                t = threading.Thread(target=srv.serve_forever, daemon=True); t.start()
                def reg(headers):
                    c = http.client.HTTPConnection("127.0.0.1", srv.server_address[1], timeout=5)
                    c.request("POST", "/v1/devices", body=json.dumps({"platform": "web"}), headers={"Content-Type": "application/json", **headers})
                    r = c.getresponse(); r.read(); c.close(); return r.status
                self.assertEqual(reg({}), 401)
                self.assertEqual(reg({"X-Hearth-Key": "wrong"}), 401)
                self.assertEqual(reg({"X-Hearth-Key": "k-test"}), 201)
                srv.shutdown(); srv.server_close()
        finally:
            del os.environ["HEARTH_REGISTRATION_KEY"]
