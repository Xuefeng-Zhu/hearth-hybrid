"""Push notification delivery interface, FakePusher for tests, and FCM v1 stub."""

from __future__ import annotations

import abc
import logging
import os
import threading
from dataclasses import dataclass, field
from pathlib import Path

LOGGER = logging.getLogger(__name__)


@dataclass(frozen=True)
class PushMessage:
    device_id: str
    push_token: str
    title: str
    body: str
    data: dict[str, str] = field(default_factory=dict)


class Pusher(abc.ABC):
    @abc.abstractmethod
    def send(self, message: PushMessage) -> bool:
        """Deliver a push notification. Return True if accepted."""


class FakePusher(Pusher):
    """In-memory pusher used by unit and integration tests."""

    def __init__(self) -> None:
        self._lock = threading.Lock()
        self._sent: list[PushMessage] = []

    def send(self, message: PushMessage) -> bool:
        with self._lock:
            self._sent.append(message)
        return True

    @property
    def sent(self) -> list[PushMessage]:
        with self._lock:
            return list(self._sent)


class FcmV1Pusher(Pusher):
    """FCM HTTP v1 pusher stub.

    Reads credentials path and project ID from environment variables so no
    secrets are ever committed. Network delivery is stubbed until deployment.
    """

    def __init__(
        self,
        credentials_path: str | None = None,
        project_id: str | None = None,
    ) -> None:
        self.credentials_path = credentials_path or os.environ.get("FCM_CREDENTIALS_PATH", "")
        self.project_id = project_id or os.environ.get("FCM_PROJECT_ID", "")

    def send(self, message: PushMessage) -> bool:
        if not self.credentials_path or not self.project_id:
            LOGGER.warning(
                "FCM stub: FCM_CREDENTIALS_PATH or FCM_PROJECT_ID unset; skipping push to %s",
                message.device_id,
            )
            return False
        if not Path(self.credentials_path).is_file():
            LOGGER.error("FCM stub: credentials file not found at %s", self.credentials_path)
            return False
        # TODO: Mint OAuth2 access token from service account JSON and POST to
        # https://fcm.googleapis.com/v1/projects/{project_id}/messages:send
        LOGGER.info(
            "FCM stub: would send push '%s' to device=%s project=%s",
            message.title,
            message.device_id,
            self.project_id,
        )
        return True
