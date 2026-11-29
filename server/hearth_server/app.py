"""HTTP server and request routing using Python stdlib http.server."""

from __future__ import annotations

import json
import urllib.parse
from http import HTTPStatus
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path
from typing import Any

from .auth import authenticate_bearer
from .db import Database
from .pusher import FcmV1Pusher, Pusher
from .scheduler import ReminderScheduler
from .tools import ConnectorTools, ToolError, weather
from pathlib import Path as _Path
import json as _json
import os
import hmac
_SKILLS = _Path(__file__).resolve().parents[2] / 'shared' / 'skills.json'
from .service import ApiError, HearthService

MAX_BODY_BYTES = 1_048_576  # 1 MiB


class HearthHTTPServer(ThreadingHTTPServer):
    allow_reuse_address = True

    def __init__(
        self,
        server_address: tuple[str, int],
        db: Database,
        service: HearthService,
        pusher: Pusher,
        scheduler: ReminderScheduler,
        tools: "ConnectorTools | None" = None,
    ) -> None:
        super().__init__(server_address, HearthRequestHandler)
        self.db = db
        self.service = service
        self.pusher = pusher
        self.scheduler = scheduler
        self.tools = tools if tools is not None else ConnectorTools()

    def server_close(self) -> None:
        self.scheduler.stop()
        super().server_close()
        self.db.close()


class HearthRequestHandler(BaseHTTPRequestHandler):
    server: HearthHTTPServer

    def log_message(self, format: str, *args: Any) -> None:  # noqa: A002
        return  # Keep test output clean; CLI enables logging if desired.

    def _send_json(self, status: int, body: dict[str, Any]) -> None:
        raw = json.dumps(body).encode("utf-8")
        self.send_response(status)
        self.send_header("Content-Type", "application/json; charset=utf-8")
        self.send_header("Content-Length", str(len(raw)))
        self.send_header("Access-Control-Allow-Origin", "*")
        self.send_header("Access-Control-Allow-Headers", "Authorization, Content-Type, X-Firebase-AppCheck, X-Hearth-Key")
        self.send_header("Access-Control-Allow-Methods", "GET, POST, PUT, OPTIONS")
        self.end_headers()
        self.wfile.write(raw)

    def _read_json(self) -> dict[str, Any]:
        length = int(self.headers.get("Content-Length", "0"))
        if length > MAX_BODY_BYTES:
            raise ApiError(413, "Request body too large")
        if length <= 0:
            return {}
        raw = self.rfile.read(length)
        try:
            parsed = json.loads(raw.decode("utf-8"))
        except (UnicodeDecodeError, json.JSONDecodeError) as exc:
            raise ApiError(400, "Invalid JSON payload") from exc
        if not isinstance(parsed, dict):
            raise ApiError(400, "JSON body must be an object")
        return parsed

    def _require_auth(self) -> str:
        device_id = authenticate_bearer(
            self.server.db,
            self.headers.get("Authorization"),
            self.headers.get("X-Firebase-AppCheck"),
        )
        if not device_id:
            raise ApiError(401, "Missing or invalid Bearer device token")
        return device_id

    def do_OPTIONS(self) -> None:  # noqa: N802
        self._send_json(HTTPStatus.NO_CONTENT, {})

    def do_GET(self) -> None:  # noqa: N802
        self._dispatch("GET")

    def do_POST(self) -> None:  # noqa: N802
        self._dispatch("POST")

    def do_PUT(self) -> None:  # noqa: N802
        self._dispatch("PUT")

    def _dispatch(self, method: str) -> None:
        parsed = urllib.parse.urlsplit(self.path)
        path = parsed.path.rstrip("/") or "/"
        query = urllib.parse.parse_qs(parsed.query)
        try:
            if method == "GET" and path == "/healthz":
                self._send_json(200, {"status": "ok"})
                return

            if method == "POST" and path == "/v1/devices":
                expected = os.environ.get("HEARTH_REGISTRATION_KEY", "")
                if expected and not hmac.compare_digest(self.headers.get("X-Hearth-Key", ""), expected):
                    raise ApiError(401, "Registration key required.")
                result = self.server.service.register_device(self._read_json())
                self._send_json(201, result)
                return

            device_id = self._require_auth()

            if path == "/v1/memory":
                if method == "GET":
                    self._send_json(200, {"notes": self.server.service.list_memory()})
                    return
                if method == "PUT":
                    result = self.server.service.put_memory(device_id, self._read_json())
                    self._send_json(200, result)
                    return

            if path == "/v1/reminders":
                if method == "GET":
                    status_filter = query.get("status", [None])[0]
                    self._send_json(200, {"reminders": self.server.service.list_reminders(status_filter)})
                    return
                if method == "POST":
                    result = self.server.service.create_reminder(device_id, self._read_json())
                    self._send_json(201, result)
                    return

            if method == "GET" and path == "/v1/timeline":
                limit_str = query.get("limit", ["50"])[0]
                try:
                    limit = int(limit_str)
                except ValueError as exc:
                    raise ApiError(400, "limit must be an integer") from exc
                self._send_json(200, {"events": self.server.service.list_timeline(limit)})
                return

            if method == "POST" and path.startswith("/v1/timeline/") and path.endswith("/undo"):
                checkpoint_id = path[len("/v1/timeline/") : -len("/undo")].strip("/")
                if not checkpoint_id or "/" in checkpoint_id:
                    raise ApiError(404, "Not found")
                result = self.server.service.undo_checkpoint(checkpoint_id)
                self._send_json(200, result)
                return

            if path in {"/v1/route-log", "/v1/route-log/stats"}:
                if method == "POST" and path == "/v1/route-log":
                    result = self.server.service.record_route_log(device_id, self._read_json())
                    self._send_json(201, result)
                    return
                if method == "GET":
                    self._send_json(200, self.server.service.get_route_log_stats())
                    return

            if method == "GET" and path == "/v1/skills":
                self._send_json(200, _json.loads(_SKILLS.read_text(encoding="utf-8")))
                return
            if path == "/v1/artifacts":
                if method == "GET":
                    self._send_json(200, {"artifacts": self.server.service.list_artifacts()})
                    return
                if method == "POST":
                    self._send_json(201, self.server.service.create_artifact(device_id, self._read_json()))
                    return
            if (path.startswith("/v1/inbox") or path == "/v1/tools/send_email") and os.environ.get("HEARTH_ENABLE_MAIL") != "1":
                raise ApiError(403, "Mail tools are disabled on this server.")
            if method == "GET" and (path == "/v1/inbox" or path.startswith("/v1/inbox/") or path == "/v1/weather"):
                try:
                    if path == "/v1/weather":
                        try:
                            lat = float(query.get("lat", [""])[0]); lon = float(query.get("lon", [""])[0])
                        except ValueError:
                            raise ApiError(400, "lat and lon are required numbers") from None
                        result = weather(lat, lon)
                    elif path == "/v1/inbox":
                        result = self.server.tools.inbox()
                    else:
                        result = self.server.tools.inbox_message(urllib.parse.unquote(path[len("/v1/inbox/"):]))
                except ToolError as err:
                    raise ApiError(err.status, str(err)) from None
                self._send_json(200, result)
                return
            if method == "GET" and path == "/v1/tools":
                self._send_json(200, self.server.tools.status())
                return
            if method == "POST" and path in {"/v1/tools/web_search", "/v1/tools/send_email"}:
                payload = self._read_json()
                try:
                    if path.endswith("web_search"):
                        result = self.server.tools.web_search(payload)
                    else:
                        result = self.server.tools.send_email(payload)
                except ToolError as err:
                    raise ApiError(err.status, str(err)) from None
                self._send_json(200, result)
                return

            raise ApiError(404, f"Route not found: {method} {path}")
        except ApiError as err:
            self._send_json(err.status_code, {"error": err.message})
        except Exception:  # pragma: no cover - unexpected server error
            self._send_json(500, {"error": "Internal server error"})


def create_server(
    host: str = "127.0.0.1",
    port: int = 8080,
    db_path: str | Path = ":memory:",
    pusher: Pusher | None = None,
    poll_interval: float = 5.0,
    start_scheduler: bool = True,
    tools: "ConnectorTools | None" = None,
) -> HearthHTTPServer:
    db = Database(db_path)
    service = HearthService(db)
    active_pusher = pusher if pusher is not None else FcmV1Pusher()
    scheduler = ReminderScheduler(db=db, pusher=active_pusher, poll_interval=poll_interval)
    server = HearthHTTPServer((host, port), db, service, active_pusher, scheduler, tools)
    if start_scheduler:
        scheduler.start()
    return server
