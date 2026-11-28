"""Validate shared/reference_router.py against every case in shared/router-test-vectors.json."""

from __future__ import annotations

import json
import sys
import unittest
from pathlib import Path

REPO_ROOT = Path(__file__).resolve().parents[2]
if str(REPO_ROOT) not in sys.path:
    sys.path.insert(0, str(REPO_ROOT))

from shared.reference_router import load_policy, route_request  # noqa: E402

VECTORS_PATH = REPO_ROOT / "shared" / "router-test-vectors.json"


class TestRouterVectors(unittest.TestCase):
    def test_all_router_vectors_pass(self) -> None:
        data = json.loads(VECTORS_PATH.read_text(encoding="utf-8"))
        vectors = data["vectors"]
        self.assertGreaterEqual(len(vectors), 20, "Need at least 20 router test vectors")

        policy = load_policy()
        for vec in vectors:
            with self.subTest(vector=vec["id"]):
                actual = route_request(vec["input"], policy=policy)
                expected = vec["expected"]
                self.assertEqual(actual["route"], expected["route"])
                self.assertEqual(actual["badge"], expected["badge"])
                self.assertEqual(actual["rule_id"], expected["rule_id"])
                self.assertTrue(actual["reason"])


if __name__ == "__main__":
    unittest.main()
