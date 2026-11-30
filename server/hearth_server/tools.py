"""Sprite connector tools (web search + email) via the Fly Sprites connector gateway.

The Sprite still makes ZERO model calls. These are plain data/action APIs that the
clients' on-device or cloud models (run on the clients) invoke through function calling:

    client model (runs on client) --functionCall--> client --HTTP--> Sprite --gateway--> Exa/Tavily/Keenable, AgentMail

Only non-model connectors are allowed; model providers on the gateway are refused.
"""

from __future__ import annotations

import json
import os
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
        """Use HEARTH_AGENTMAIL_INBOX, else our own inbox, else (plan limit) the existing "Hearth" inbox."""
        if self._inbox:
            return self._inbox
        configured = os.environ.get("HEARTH_AGENTMAIL_INBOX", "").strip()
        if configured:
            self._inbox = configured
            return configured
        listing = self._call(MAIL_PROVIDER, "GET", "v0/inboxes?limit=100", None)
        boxes = [b for b in listing.get("inboxes") or [] if isinstance(b, dict)]
        pick = next((b for b in boxes if b.get("client_id") == INBOX_CLIENT_ID), None)
        if pick is None:
            try:
                pick = self._call(MAIL_PROVIDER, "POST", "v0/inboxes", {
                    "username": INBOX_USERNAME, "display_name": "Hearth Hybrid", "client_id": INBOX_CLIENT_ID})
            except ToolError:
                pick = next((b for b in boxes if b.get("display_name") == "Hearth"), None)
        inbox = (pick or {}).get("inbox_id") or (pick or {}).get("email")
        if not isinstance(inbox, str) or "@" not in inbox:
            raise ToolError("Could not open a Hearth inbox.", 502)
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

    def reply_email(self, message_id: str, payload: dict[str, Any]) -> dict[str, Any]:
        if payload.get("confirmed") is not True:
            raise ToolError("The user must confirm this reply in the app before it is sent.", 409)
        text = str(payload.get("text") or "").strip()
        if not message_id or len(message_id) > 512 or not text or len(text) > 10_000:
            raise ToolError("message id and text (<=10000) are required.", 400)
        inbox = self._ensure_inbox()
        data = self._call(MAIL_PROVIDER, "POST",
                          f"v0/inboxes/{quote(inbox, safe='')}/messages/{quote(message_id, safe='')}/reply",
                          {"text": text, "labels": ["hearth-hybrid"]})
        return {"sent": True, "from": inbox, "in_reply_to": message_id, "message_id": data.get("message_id")}

    def feed(self, payload: dict[str, Any]) -> dict[str, Any]:
        """Topic digest for Home Feed: one plain search per topic (no model)."""
        topics = payload.get("topics") or []
        if not isinstance(topics, list) or not all(isinstance(t, str) for t in topics):
            raise ToolError("topics must be a list of strings.", 400)
        topics = [t.strip()[:120] for t in topics if t.strip()][:4]
        if not topics:
            raise ToolError("At least one topic is required.", 400)
        sections = []
        for topic in topics:
            try:
                res = self.web_search({"query": f"latest news {topic}", "max_results": 3})
                sections.append({"topic": topic, "results": res["results"], "provider": res["provider"]})
            except ToolError as err:
                sections.append({"topic": topic, "results": [], "error": str(err)})
        return {"sections": sections}

    # ---- inbox (AgentMail, read-only) ------------------------------------
    def inbox(self, limit: int = 20) -> dict[str, Any]:
        inbox = self._ensure_inbox()
        data = self._call(MAIL_PROVIDER, "GET",
                          f"v0/inboxes/{quote(inbox, safe='')}/messages?limit={max(1, min(limit, 50))}", None)
        items = []
        for m in data.get("messages") or []:
            if not isinstance(m, dict):
                continue
            items.append({
                "id": m.get("message_id"), "thread_id": m.get("thread_id"),
                "from": m.get("from"), "to": m.get("to"), "subject": str(m.get("subject") or "")[:300],
                "preview": str(m.get("preview") or "")[:400], "labels": m.get("labels") or [],
                "timestamp": m.get("timestamp") or m.get("created_at"),
            })
        return {"address": inbox, "messages": items}

    def inbox_message(self, message_id: str) -> dict[str, Any]:
        if not message_id or len(message_id) > 512:
            raise ToolError("message id required", 400)
        inbox = self._ensure_inbox()
        m = self._call(MAIL_PROVIDER, "GET",
                       f"v0/inboxes/{quote(inbox, safe='')}/messages/{quote(message_id, safe='')}", None)
        return {"id": m.get("message_id"), "from": m.get("from"), "to": m.get("to"),
                "subject": m.get("subject"), "text": str(m.get("text") or m.get("extracted_text") or "")[:20000],
                "timestamp": m.get("timestamp")}


def weather(lat: float, lon: float, transport: Transport | None = None) -> dict[str, Any]:
    """Current conditions + 3-day forecast from Open-Meteo (no key, no model)."""
    if not (-90 <= lat <= 90 and -180 <= lon <= 180):
        raise ToolError("lat/lon out of range", 400)
    url = ("https://api.open-meteo.com/v1/forecast?latitude=%.4f&longitude=%.4f"
           "&current=temperature_2m,weather_code,wind_speed_10m"
           "&daily=temperature_2m_max,temperature_2m_min,weather_code,precipitation_probability_max"
           "&forecast_days=3&timezone=auto&temperature_unit=fahrenheit&wind_speed_unit=mph" % (lat, lon))
    data = (transport or _http)("GET", url, None, 8)
    return {"current": data.get("current"), "daily": data.get("daily"), "timezone": data.get("timezone"),
            "units": data.get("current_units"), "source": "open-meteo.com"}
