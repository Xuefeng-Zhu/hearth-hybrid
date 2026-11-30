"""Threads, custom skills, goals, memory kinds, reminder runs/cancel."""

from __future__ import annotations

from test_server_api import TestServerAPI


class TestExtras(TestServerAPI):
    def _tok(self) -> str:
        return self._register_device("web", "")[1]

    def test_threads_messages_search_delete_undo(self) -> None:
        t = self._tok()
        s, b = self._request("POST", "/v1/threads", {}, token=t)
        self.assertEqual(s, 201)
        tid = b["thread"]["id"]
        s, _ = self._request("POST", f"/v1/threads/{tid}/messages", {"role": "user", "content": "Plan taco night for Friday"}, token=t)
        self.assertEqual(s, 201)
        self._request("POST", f"/v1/threads/{tid}/messages", {"role": "assistant", "content": "Sure", "meta": {"badge": "Cloud"}}, token=t)
        s, b = self._request("GET", f"/v1/threads/{tid}/messages", token=t)
        self.assertEqual([m["role"] for m in b["messages"]], ["user", "assistant"])
        self.assertEqual(b["thread"]["title"], "Plan taco night for Friday")
        self.assertEqual(b["messages"][1]["meta"], {"badge": "Cloud"})
        s, b = self._request("GET", "/v1/threads/search?q=taco", token=t)
        self.assertEqual(len(b["results"]), 1)
        s, b = self._request("PUT", f"/v1/threads/{tid}", {"title": "Tacos", "summary": "Friday tacos", "pinned": True}, token=t)
        self.assertEqual(b["thread"]["summary"], "Friday tacos")
        s, b = self._request("DELETE", f"/v1/threads/{tid}", token=t)
        chk = b["checkpoint_id"]
        _, b = self._request("GET", "/v1/threads", token=t)
        self.assertEqual(b["threads"], [])
        self._request("POST", f"/v1/timeline/{chk}/undo", token=t)
        _, b = self._request("GET", "/v1/threads", token=t)
        self.assertEqual(len(b["threads"]), 1)
        s, _ = self._request("POST", f"/v1/threads/{tid}/messages", {"role": "system", "content": "x"}, token=t)
        self.assertEqual(s, 400)

    def test_custom_skills(self) -> None:
        t = self._tok()
        s, b = self._request("POST", "/v1/skills", {"name": "Packing list", "markdown": "1. Pack"}, token=t)
        self.assertEqual(s, 201)
        sid = b["skill"]["id"]
        _, b = self._request("GET", "/v1/skills", token=t)
        names = {sk["title"]: sk["builtin"] for sk in b["skills"]}
        self.assertFalse(names["Packing list"])
        self.assertIn(True, names.values())
        s, b = self._request("PUT", f"/v1/skills/{sid}", {"name": "Packing", "markdown": "2"}, token=t)
        self.assertEqual(s, 200)
        self._request("POST", f"/v1/timeline/{b['checkpoint_id']}/undo", token=t)
        _, b = self._request("GET", "/v1/skills", token=t)
        self.assertIn("Packing list", [sk["title"] for sk in b["skills"]])
        s, _ = self._request("DELETE", f"/v1/skills/{sid}", token=t)
        self.assertEqual(s, 200)

    def test_goals(self) -> None:
        t = self._tok()
        s, b = self._request("POST", "/v1/goals", {"title": "Run 5k", "target_date": "2026-12-31", "progress": 20}, token=t)
        self.assertEqual(s, 201)
        gid = b["goal"]["id"]
        s, b = self._request("PUT", f"/v1/goals/{gid}", {"progress": 60}, token=t)
        self.assertEqual(b["goal"]["progress"], 60)
        self.assertEqual(b["goal"]["title"], "Run 5k")
        s, _ = self._request("PUT", f"/v1/goals/{gid}", {"progress": 101}, token=t)
        self.assertEqual(s, 400)
        _, b = self._request("GET", "/v1/goals", token=t)
        self.assertEqual(b["goals"][0]["progress"], 60)

    def test_memory_kind(self) -> None:
        t = self._tok()
        s, _ = self._request("PUT", "/v1/memory", {"key": "Alyssa", "value": "partner", "kind": "person"}, token=t)
        self.assertEqual(s, 200)
        _, b = self._request("GET", "/v1/memory", token=t)
        self.assertEqual(b["notes"][0]["kind"], "person")
        s, _ = self._request("PUT", "/v1/memory", {"key": "x", "value": "y", "kind": "bogus"}, token=t)
        self.assertEqual(s, 400)

    def test_reminder_runs_and_cancel(self) -> None:
        t = self._tok()
        _, b = self._request("POST", "/v1/reminders", {"title": "Trash", "due_at": "2020-01-01T00:00:00Z"}, token=t)
        rid = b["reminder"]["id"]
        self.server.scheduler.run_once()
        _, b = self._request("GET", f"/v1/reminders/{rid}/runs", token=t)
        self.assertEqual(len(b["runs"]), 1)
        _, b = self._request("POST", "/v1/reminders", {"title": "Later", "due_at": "2099-01-01T00:00:00Z"}, token=t)
        rid2 = b["reminder"]["id"]
        s, b = self._request("POST", f"/v1/reminders/{rid2}/cancel", token=t)
        self.assertEqual(s, 200)
        self._request("POST", f"/v1/timeline/{b['checkpoint_id']}/undo", token=t)
        _, b = self._request("GET", "/v1/reminders?status=scheduled", token=t)
        self.assertIn(rid2, [r["id"] for r in b["reminders"]])
