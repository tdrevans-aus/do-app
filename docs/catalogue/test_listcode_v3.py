#!/usr/bin/env python3
"""Tests for listcode_v3.py (Spec 21, a draft): any interval in the list code.

    python3 docs/catalogue/test_listcode_v3.py
"""

import pathlib
import random
import sys
import unittest

HERE = pathlib.Path(__file__).resolve().parent
sys.path.insert(0, str(HERE))

import listcode_v2 as V2  # noqa: E402
import listcode_v3 as L  # noqa: E402


class Version3(unittest.TestCase):
    def test_examples_round_trip(self):
        rows, longest = L.examples()
        for label, _, payload, raw in rows:
            self.assertEqual(payload[0], 3, label)
            r = L.decode(raw)
            self.assertEqual(L.encode(r["areas"], r["ordinals"], r["choices"]), raw, label)
        self.assertLessEqual(len(longest), L.MAX_PAYLOAD_BYTES)
        self.assertEqual(L.decode(L.base32_encode(longest))["ordinals"], list(range(470, 480)))

    def test_choice_word(self):
        # Ordinal 0, every 10 days: 0 * 512 + 0 * 128 + 10 = 0x00000a.
        self.assertEqual(L.encode_payload(["home", "car"], [0, 2], {0: (10, "DAY")})[4:7], bytes([0, 0, 10]))
        # Ordinal 2, every 3 weeks: 2 * 512 + 1 * 128 + 3 = 1155 = 0x000483.
        self.assertEqual(L.encode_payload([], [2], {2: (3, "WEEK")})[4:7], bytes([0x00, 0x04, 0x83]))
        # Ordinal 479, every 99 years: 479 * 512 + 3 * 128 + 99 = 245731 = 0x03bfe3.
        self.assertEqual(L.encode_payload([], [479], {479: (99, "YEAR")})[-4:-1], bytes([0x03, 0xBF, 0xE3]))

    def test_must_fail(self):
        for code, expected, why in L.must_fail():
            self.assertEqual(L.error_of(code), expected, why)

    def test_version_2_codes_still_read_unchanged(self):
        for raw in ["08001V0", "082G21BD", "082G21800JWG", "0800G0000000000010ERHK0"]:
            self.assertEqual(L.decode(raw), V2.decode(raw), raw)

    def test_a_version_2_reader_says_newer_do_for_version_3(self):
        rows, _ = L.examples()
        for label, _, _, raw in rows:
            with self.assertRaises(V2.ListCodeError) as e:
                V2.decode(raw)
            self.assertEqual(e.exception.error, "version", label)

    def test_encoder_refuses(self):
        for bad in [{0: (0, "DAY")}, {0: (100, "DAY")}, {0: (1, "HOUR")}, {0: (1.5, "DAY")}, {2: (1, "DAY")}]:
            with self.assertRaises(ValueError):
                L.encode_payload([], [0], bad)
        with self.assertRaises(ValueError):  # 11 choices with the full bitmap: 3 + 60 + 33 + 1 = 97 bytes
            L.encode_payload([], list(range(469, 480)), {k: (1, "DAY") for k in range(469, 480)})

    def test_random_round_trip(self):
        rng = random.Random(21)
        for _ in range(2000):
            ordinals = sorted(rng.sample(range(0, 160), rng.randint(0, 20)))
            choices = {k: (rng.randint(1, 99), rng.choice(L.UNITS)) for k in ordinals if rng.random() < 0.4}
            areas = [a for a in L.AREA_BITS if rng.random() < 0.3]
            raw = L.encode(areas, ordinals, choices)
            r = L.decode(raw)
            self.assertEqual((r["areas"], r["ordinals"], r["choices"]), (areas, ordinals, choices))


if __name__ == "__main__":
    unittest.main()
