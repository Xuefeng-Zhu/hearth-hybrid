"""Tiny reference implementation of shared/routing-policy.json.

All three clients (Web, Android, iOS) implement this exact rule evaluation
order and validate against shared/router-test-vectors.json.
"""

from __future__ import annotations

import json
from pathlib import Path
from typing import Any

POLICY_PATH = Path(__file__).resolve().parent / "routing-policy.json"


def load_policy(path: Path = POLICY_PATH) -> dict[str, Any]:
    with path.open("r", encoding="utf-8") as fh:
        return json.load(fh)


def _lookup(data: dict[str, Any], dotted_key: str) -> Any:
    current: Any = data
    for part in dotted_key.split("."):
        if not isinstance(current, dict) or part not in current:
            return None
        current = current[part]
    return current


def route_request(
    request: dict[str, Any],
    policy: dict[str, Any] | None = None,
) -> dict[str, str]:
    """Evaluate a routing request against the shared policy (first match wins)."""
    active_policy = policy if policy is not None else load_policy()
    for rule in active_policy["rules"]:
        conditions = rule.get("when", {})
        if all(_lookup(request, key) == expected for key, expected in conditions.items()):
            return {
                "route": rule["route"],
                "badge": rule["badge"],
                "rule_id": rule["id"],
                "reason": rule["reason"],
            }
    raise ValueError("Routing policy has no matching default rule")
