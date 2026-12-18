"""Unit tests for one-time pairing and private release selection."""
import importlib.util
from pathlib import Path
import sys
import types
import unittest

SOURCE = Path(__file__).resolve().parents[1] / "haos/custom_components/familynet_tv"


def load(name):
    spec = importlib.util.spec_from_file_location(name, SOURCE / (name + ".py"))
    module = importlib.util.module_from_spec(spec)
    sys.modules[name] = module
    spec.loader.exec_module(module)
    return module


try:
    import aiohttp  # noqa: F401
except ImportError:
    # Metadata selection does not use HTTP; integration tests use actual aiohttp.
    sys.modules["aiohttp"] = types.ModuleType("aiohttp")

Pairings = load("pairing").Pairings
pick = load("releases").pick


class PairTests(unittest.TestCase):
    def setUp(self):
        self.now = 17
        self.pairs = Pairings(lambda: self.now)
        self.tv, self.challenge, self.code = "T" * 43, "C" * 43, "A" * 43
        self.key, self.phone = self.pairs.begin(self.tv, self.challenge)

    def test_pairing_is_bound_to_configured_origin(self):
        local = "https://home.example.test"
        pair, phone = self.pairs.begin(self.tv, self.challenge, local)
        with self.assertRaises(PermissionError):
            self.pairs.approve(pair, phone, "https://outside.example.test")
        state, challenge = self.pairs.approve(pair, phone, local)
        self.assertEqual(challenge, self.challenge)
        self.pairs.callback(state, self.code)
        self.assertEqual(self.pairs.poll(pair, self.tv), {"code": self.code})

    def test_one_way_and_one_use(self):
        self.assertEqual(self.pairs.poll(self.key, self.tv), {"pending": True})
        with self.assertRaises(PermissionError):
            self.pairs.approve(self.key, self.tv)
        state, challenge = self.pairs.approve(self.key, self.phone)
        self.assertEqual(challenge, self.challenge)
        with self.assertRaises(PermissionError):
            self.pairs.approve(self.key, self.phone)
        with self.assertRaises(PermissionError):
            self.pairs.poll(self.key, self.phone)
        self.pairs.callback(state, self.code)
        with self.assertRaises(KeyError):
            self.pairs.callback(state, "Z" * 43)
        self.assertEqual(self.pairs.poll(self.key, self.tv), {"code": self.code})
        with self.assertRaises(KeyError):
            self.pairs.poll(self.key, self.tv)

    def test_expiry_and_limit(self):
        for _ in range(31):
            self.pairs.begin(self.tv, self.challenge)
        with self.assertRaises(OverflowError):
            self.pairs.begin(self.tv, self.challenge)
        self.now += 300
        with self.assertRaises(KeyError):
            self.pairs.approve(self.key, self.phone)
        self.pairs.begin(self.tv, self.challenge)


def release(number, **kwargs):
    payload = {
        "tag_name": f"familynet-tv-build-{number}", "prerelease": True,
        "body": f"FamilyNet-TV-Version: 0.3.0-b{number}",
        "assets": [{"name": "FamilyNet-TV.apk", "state": "uploaded",
                    "digest": "sha256:" + "a" * 64, "size": 123, "id": number}],
    }
    return payload | kwargs


class ReleaseTests(unittest.TestCase):
    def test_filters_other_projects_drafts_and_downgrade(self):
        candidate = pick([release(4), release(7, draft=True), release(8, tag_name="familynet-vpn-8"),
                          release(13, body="FamilyNet-TV-Version: 0.3.0-b12"), release(5)])
        self.assertEqual(candidate["version_code"], 100005)
        self.assertEqual(candidate["asset_id"], 5)

    def test_requires_digest_and_expected_filename(self):
        bad = release(3)
        bad["assets"][0]["digest"] = None
        self.assertIsNone(pick([bad]))
        bad["assets"][0].update(digest="sha256:" + "a" * 64, name="other.apk")
        self.assertIsNone(pick([bad]))


if __name__ == "__main__":
    unittest.main()
