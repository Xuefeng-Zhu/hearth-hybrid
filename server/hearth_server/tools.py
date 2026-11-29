"""Sprite connector tools (web search + email) via the Fly Sprites connector gateway.

The Sprite still makes ZERO model calls. These are plain data/action APIs that the
clients' on-device or cloud models (run on the clients) invoke through function calling:

    client model (runs on client) --functionCall--> client --HTTP--> Sprite --gateway--> Exa/Tavily/Keenable, AgentMail

Only non-model connectors are allowed; model providers on the gateway are refused.
"""

from __future__ import annotations

import json
import re
import threading
import time
from typing import Any, Callable
from urllib.error import HTTPError, URLError
from urllib.parse import quote, urlsplit
from urllib.request import Request, urlopen

GATEWAY = "https://api.sprites.dev/v1/gateway"
SEARCH_PROVIDERS = ("tavily", "exa", "keenable")
MAIL_PROVIDER = "agentmail"
ALLOWED_PROVIDERS = frozenset(SEARCH_PROVIDERS + (MAIL_PROVIDER,))
SEGMENT = re.compile(r"^[A-Za-z0-9_-]+$")
EMAIL = re.compile(r"^[^@\s,;<>]+@[^@\s,;<>]+\.[A-Za-z]{2,}$")
INBOX_USERNAME = "hearth-hybrid"
INBOX_CLIENT_ID = "hearth-hybrid-main"


class ToolError(Exception):
    def __init__(self, message: str, status: int = 502) -> None:
        super().__init__(message)
        self.status = status


Transport = Callable[[str, str, "dict[str, Any] | None", float], Any]


def _http(method: str, url: str, body: dict[str, Any] | None, timeout: float) -> Any:
    data = json.dumps(body).encode("utf-8") if body is not None else None
    req = Request(url, data=data, method=method, headers={"Accept": "application/json"})
    if data is not None:
        req.add_header("Content-Type", "application/json")
    try:
        with urlopen(req, timeout=timeout) as resp:  # noqa: S310 (fixed https gateway host)
            return json.loads(resp.read(4 * 1024 * 1024) or b"{}")
    except HTTPError as err:
        raise ToolError(f"Connector returned HTTP {err.code}.", 502) from None
    except (URLError, TimeoutError, OSError, ValueError):
        raise ToolError("Connector gateway unavailable.", 503) from None


class ConnectorTools:
    def __init__(self, transport: Transport | None = None, cache_seconds: float = 300.0) -> None:
        self._transport = transport or _http
        self._cache_seconds = cache_seconds
        self._lock = threading.Lock()
        self._connections: dict[str, str] = {}
        self._fetched_at = 0.0
        self._inbox: str | None = None

    # ---- discovery -------------------------------------------------------
    def connections(self, refresh: bool = False) -> dict[str, str]:
        with self._lock:
            if not refresh and self._fetched_at and time.time() - self._fetched_at < self._cache_seconds:
                return dict(self._connections)
        data = self._transport("GET", f"{GATEWAY}/list", None, 8)
        found: dict[str, str] = {}
        for entry in (data or {}).get("connections") or []:
            if not isinstance(entry, dict):
                continue
            provider = entry.get("provider")
            if provider not in ALLOWED_PROVIDERS or entry.get("authorized") is False:
                continue
            base = entry.get("gateway_base_url") or ""
            parts = urlsplit(base)
            prefix = f"/v1/gateway/{provider}/"
            if (parts.scheme, parts.netloc) != ("https", "api.sprites.dev") or not parts.path.startswith(prefix):
                continue
            conn_id = parts.path[len(prefix):].strip("/") or entry.get("connection_id") or ""
            if SEGMENT.match(conn_id):
                found.setdefault(provider, conn_id)
        with self._lock:
            self._connections, self._fetched_at = found, time.time()
        return dict(found)

    def status(self) -> dict[str, Any]:
        try:
            conns = self.connections()
        except ToolError:
            conns = {}
        search = next((p for p in SEARCH_PROVIDERS if p in conns), None)
        return {
            "web_search": {"available": search is not None, "provider": search},
            "send_email": {"available": MAIL_PROVIDER in conns, "provider": MAIL_PROVIDER if MAIL_PROVIDER in conns else None,
                           "requires_confirmation": True},
        }

    def _call(self, provider: str, method: str, path: str, body: dict[str, Any] | None, timeout: float = 20) -> Any:
        conn = self.connections().get(provider)
        if not conn:
            raise ToolError(f"No {provider} connector is granted to this Sprite.", 503)
        return self._transport(method, f"{GATEWAY}/{provider}/{conn}/{path}", body, timeout)

    # ---- web search ------------------------------------------------------
    def web_search(self, payload: dict[str, Any]) -> dict[str, Any]:
        query = str(payload.get("query") or "").strip()
        if not query or len(query) > 400:
            raise ToolError("query is required (max 400 chars).", 400)
        try:
            count = max(1, min(int(payload.get("max_results") or 5), 8))
        except (TypeError, ValueError):
            count = 5
        conns = self.connections()
        provider = next((p for p in SEARCH_PROVIDERS if p in conns), None)
        if provider is None:
            raise ToolError("No search connector is granted to this Sprite.", 503)
        if provider == "tavily":
            data = self._call(provider, "POST", "search", {"query": query, "max_results": count})
            rows = [(r.get("title"), r.get("url"), r.get("content"), r.get("published_date")) for r in data.get("results") or []]
        elif provider == "exa":
            data = self._call(provider, "POST", "search", {
                "query": query, "numResults": count, "contents": {"highlights": {"maxCharacters": 400}}})
            rows = [(r.get("title"), r.get("url"), " ".join(r.get("highlights") or [])[:600], r.get("publishedDate"))
                    for r in data.get("results") or []]
        else:
            data = self._call(provider, "POST", "v1/search", {"query": query, "max_results": count, "snippet_max_length": 400})
            rows = [(r.get("title"), r.get("url"), r.get("snippet") or r.get("description"), r.get("published"))
                    for r in data.get("results") or []]
        results = []
        for title, url, snippet, published in rows:
            if not isinstance(url, str) or urlsplit(url).scheme not in ("http", "https"):
                continue
            results.append({"title": str(title or url)[:200], "url": url[:2000],
                            "snippet": str(snippet or "")[:600], "published": published})
            if len(results) >= count:
                break
        return {"provider": provider, "query": query, "results": results}

    # ---- email -----------------------------------------------------------
    def _ensure_inbox(self) -> str:
        if self._inbox:
            return self._inbox
        data = self._call(MAIL_PROVIDER, "POST", "v0/inboxes", {
            "username": INBOX_USERNAME, "display_name": "Hearth Hybrid", "client_id": INBOX_CLIENT_ID})
        inbox = data.get("inbox_id") or data.get("email")
        if not isinstance(inbox, str) or "@" not in inbox:
            raise ToolError("Could not open the Hearth Hybrid inbox.", 502)
        self._inbox = inbox
        return inbox

    def send_email(self, payload: dict[str, Any]) -> dict[str, Any]:
        if payload.get("confirmed") is not True:
            raise ToolError("The user must confirm this email in the app before it is sent.", 409)
        to = str(payload.get("to") or "").strip()
        subject = str(payload.get("subject") or "").strip()
        text = str(payload.get("text") or "").strip()
        if not EMAIL.match(to):
            raise ToolError("A single valid recipient address is required.", 400)
        if not subject or len(subject) > 200 or not text or len(text) > 10_000:
            raise ToolError("subject (<=200) and text (<=10000) are required.", 400)
        inbox = self._ensure_inbox()
        data = self._call(MAIL_PROVIDER, "POST", f"v0/inboxes/{quote(inbox, safe='')}/messages/send",
                          {"to": [to], "subject": subject, "text": text, "labels": ["hearth-hybrid"]})
        return {"sent": True, "from": inbox, "to": to, "message_id": data.get("message_id")}
