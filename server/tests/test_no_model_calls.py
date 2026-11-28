"""Enforce the hackathon guardrail: the Sprite server makes ZERO LLM/model calls."""

from __future__ import annotations

import re
import unittest
from pathlib import Path

SERVER_ROOT = Path(__file__).resolve().parents[1]
THIS_FILE = Path(__file__).resolve()

FORBIDDEN_PATTERNS = [
    re.compile(r"generativelanguage", re.IGNORECASE),
    re.compile(r"aiplatform", re.IGNORECASE),
    re.compile(r"\bopenai\b", re.IGNORECASE),
    re.compile(r"\banthropic\b", re.IGNORECASE),
    re.compile(r"firebase[\s_-]*ai", re.IGNORECASE),
    re.compile(r"\bgoogle\.genai\b", re.IGNORECASE),
    re.compile(r"\bgoogle\.generativeai\b", re.IGNORECASE),
    re.compile(r"\bvertexai\b", re.IGNORECASE),
]


class TestNoModelCalls(unittest.TestCase):
    def test_server_contains_no_model_sdks_or_endpoints(self) -> None:
        source_files = sorted(
            p for p in SERVER_ROOT.rglob("*.py") if p.resolve() != THIS_FILE
        )
        self.assertGreater(len(source_files), 0, "Expected server Python files to scan")

        violations: list[str] = []
        for path in source_files:
            content = path.read_text(encoding="utf-8")
            for lineno, line in enumerate(content.splitlines(), start=1):
                for pattern in FORBIDDEN_PATTERNS:
                    if pattern.search(line):
                        rel = path.relative_to(SERVER_ROOT)
                        violations.append(f"{rel}:{lineno} matched /{pattern.pattern}/: {line.strip()}")

        self.assertEqual(
            violations,
            [],
            "Server source must not import model SDKs or reference model endpoints:\n"
            + "\n".join(violations),
        )


if __name__ == "__main__":
    unittest.main()
