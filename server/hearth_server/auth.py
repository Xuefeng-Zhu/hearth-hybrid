"""Per-device bearer token auth with TODO hooks for Firebase ID token & App Check."""

from __future__ import annotations

import hashlib
import secrets
from typing import Any

from .db import Database


def generate_device_token() -> str:
    return secrets.token_urlsafe(32)


def hash_token(token: str) -> str:
    return hashlib.sha256(token.encode("utf-8")).hexdigest()


def verify_firebase_id_token(_id_token: str) -> dict[str, Any] | None:
    """TODO: Verify Firebase Auth anonymous ID token via Google JWKS certs."""
    return None


def verify_app_check_token(_app_check_token: str | None) -> bool:
    """TODO: Verify X-Firebase-AppCheck JWT when enforced in production."""
    return True


def authenticate_bearer(
    db: Database,
    authorization_header: str | None,
    app_check_header: str | None = None,
) -> str | None:
    """Return authenticated device_id for a valid Bearer token, else None."""
    if not verify_app_check_token(app_check_header):
        return None
    if not authorization_header:
        return None
    scheme, _, token = authorization_header.partition(" ")
    if scheme.lower() != "bearer" or not token.strip():
        return None
    token_digest = hash_token(token.strip())
    with db.transaction() as conn:
        row = conn.execute(
            "SELECT id FROM devices WHERE token_hash = ?",
            (token_digest,),
        ).fetchone()
    if row is not None:
        return str(row["id"])
    # Fallback hook for future Firebase ID-token auth.
    claims = verify_firebase_id_token(token.strip())
    if claims and "sub" in claims:
        return str(claims["sub"])
    return None
