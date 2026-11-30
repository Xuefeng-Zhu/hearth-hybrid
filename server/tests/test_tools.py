"""Connector tools (web search + email) through a fake Sprites gateway."""

from __future__ import annotations

import unittest

from hearth_server.tools import ConnectorTools, ToolError

LIST = {"connections": [
    {"provider": "meta", "gateway_base_url": "https://api.sprites.dev/v1/gateway/meta/m1"},
    {"provider": "exa", "gateway_base_url": "https://api.sprites.dev/v1/gateway/exa/e1"},
    {"provider": "agentmail", "gateway_base_url": "https://api.sprites.dev/v1/gateway/agentmail/a1"},
    {"provider": "tavily", "authorized": False, "gateway_base_url": "https://api.sprites.dev/v1/gateway/tavily/t1"},
    {"provider": "exa", "gateway_base_url": "https://evil.example/v1/gateway/exa/x"},
]}


class FakeGateway:
    def __init__(self) -> None:
        self.calls: list[tuple[str, str, object]] = []

    def __call__(self, method, url, body, timeout):
        self.calls.append((method, url, body))
        if url.endswith("/list"):
            return LIST
        if url.endswith("/exa/e1/search"):
            return {"results": [
                {"title": "Kids museum", "url": "https://example.org/m", "highlights": ["Great for toddlers"]},
                {"title": "bad", "url": "javascript:alert(1)"},
            ]}
        if url.endswith("/agentmail/a1/v0/inboxes?limit=100"):
            return {"inboxes": []}
        if url.endswith("/agentmail/a1/v0/inboxes"):
            return {"inbox_id": "hearth-hybrid@agentmail.to"}
        if url.endswith("/messages/send"):
            return {"message_id": "m-1"}
        if url.endswith("/reply"):
            return {"message_id": "m-2"}
        raise AssertionError(url)


class ToolsTest(unittest.TestCase):
    def setUp(self) -> None:
        self.gw = FakeGateway()
        self.tools = ConnectorTools(transport=self.gw)

    def test_only_non_model_granted_connectors(self) -> None:
        self.assertEqual(self.tools.connections(), {"exa": "e1", "agentmail": "a1"})
        status = self.tools.status()
        self.assertEqual(status["web_search"]["provider"], "exa")
        self.assertTrue(status["send_email"]["requires_confirmation"])

    def test_web_search_normalizes_and_drops_unsafe_urls(self) -> None:
        out = self.tools.web_search({"query": "toddler museums", "max_results": 3})
        self.assertEqual(out["provider"], "exa")
        self.assertEqual([r["url"] for r in out["results"]], ["https://example.org/m"])
        self.assertEqual(out["results"][0]["snippet"], "Great for toddlers")

    def test_web_search_requires_query(self) -> None:
        with self.assertRaises(ToolError) as ctx:
            self.tools.web_search({"query": " "})
        self.assertEqual(ctx.exception.status, 400)

    def test_send_email_requires_confirmation(self) -> None:
        with self.assertRaises(ToolError) as ctx:
            self.tools.send_email({"to": "a@b.com", "subject": "Hi", "text": "x"})
        self.assertEqual(ctx.exception.status, 409)
        self.assertFalse(any("send" in c[1] for c in self.gw.calls))

    def test_send_email_validates_single_recipient(self) -> None:
        with self.assertRaises(ToolError):
            self.tools.send_email({"to": "a@b.com, c@d.com", "subject": "Hi", "text": "x", "confirmed": True})

    def test_send_email_confirmed(self) -> None:
        out = self.tools.send_email({"to": "grandma@example.com", "subject": "Dinner", "text": "See you at 6", "confirmed": True})
        self.assertTrue(out["sent"])
        self.assertEqual(out["from"], "hearth-hybrid@agentmail.to")
        send = [c for c in self.gw.calls if c[1].endswith("/send")][0]
        self.assertEqual(send[2]["to"], ["grandma@example.com"])

    def test_reply_requires_confirmation_then_sends(self) -> None:
        with self.assertRaises(ToolError) as ctx:
            self.tools.reply_email("abc", {"text": "Thanks"})
        self.assertEqual(ctx.exception.status, 409)
        out = self.tools.reply_email("abc", {"text": "Thanks", "confirmed": True})
        self.assertEqual(out["in_reply_to"], "abc")

    def test_feed_topics(self) -> None:
        out = self.tools.feed({"topics": ["museums", " ", "parks", "a", "b", "c"]})
        self.assertEqual([s["topic"] for s in out["sections"]], ["museums", "parks", "a", "b"])
        self.assertEqual(out["sections"][0]["results"][0]["url"], "https://example.org/m")
        with self.assertRaises(ToolError):
            self.tools.feed({"topics": []})


if __name__ == "__main__":
    unittest.main()
