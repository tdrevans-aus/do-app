#!/usr/bin/env python3
"""Tests for listcode_v2.py, the reference list code (docs/web/LIST-FORMAT.md version 2).

    python3 docs/catalogue/test_listcode_v2.py

The exact bytes and codes here are the ones LIST-FORMAT.md section 7 publishes; the website
(web/test/listcode.test.js) and the app (ListCodeV2Test.kt) pin the same values.
"""

import json
import pathlib
import random
import sys
import unittest

HERE = pathlib.Path(__file__).resolve().parent
sys.path.insert(0, str(HERE))

import listcode_v2 as L  # noqa: E402

FORMAT_DOC = HERE.parent / "web" / "LIST-FORMAT.md"

EXAMPLES = {
    "a": ("02 00 00 ec", "DO-0800-1V0", "08001V0"),
    "b": ("02 05 01 05 6d", "DO-082G-21BD", "082G21BD"),
    "c": ("02 05 01 05 00 04 b9", "DO-082G-2180-0JWG", "082G21800JWG"),
    "d": ("02 00 08 00 00 00 00 00 00 00 08 1d 88 cc", "DO-0800-G000-0000-0000-10ER-HK0", "0800G0000000000010ERHK0"),
    "e": ("02 00 08 00 00 00 00 00 00 00 10 1e 04 ad", "DO-0800-G000-0000-0000-20F0-9B8", "0800G0000000000020F09B8"),
}
LONGEST = ("0803R000000000000000000000000000000000000000000000000000000000000000000000000000000000000"
           "000000003ZZZT00X20YJ0Q9GFN09TM5XC3EQ1ZC13P8KV8AXP5YW37EHQQGXVWFA8")


def hexb(text):
    return bytes(int(x, 16) for x in text.split())


class Examples(unittest.TestCase):
    def test_section_7_examples_encode_byte_for_byte(self):
        rows, longest = L.examples()
        self.assertEqual(list(EXAMPLES), [label.strip("()") for label, _, _, _ in rows])
        for (label, _, payload, raw), (want_hex, want_code, want_raw) in zip(rows, EXAMPLES.values()):
            self.assertEqual(hexb(want_hex), payload, label)
            self.assertEqual(want_raw, raw, label)
            self.assertEqual(want_code, L.format_code(raw), label)
        self.assertEqual(LONGEST, L.base32_encode(longest))
        self.assertEqual(96, len(longest))
        self.assertEqual(154, len(LONGEST))

    def test_section_7_examples_decode(self):
        a = L.decode(EXAMPLES["a"][1])
        self.assertEqual({"version": 2, "areas": [], "ordinals": [], "choices": {}, "raw": "08001V0"}, a)
        b = L.decode(EXAMPLES["b"][1])
        self.assertEqual((["home", "car"], [0, 2], {}), (b["areas"], b["ordinals"], b["choices"]))
        c = L.decode(EXAMPLES["c"][1])
        self.assertEqual(([0, 2], {0: 4}), (c["ordinals"], c["choices"]))
        d = L.decode(EXAMPLES["d"][1])
        self.assertEqual(([59], {59: 8}), (d["ordinals"], d["choices"]))
        e = L.decode(EXAMPLES["e"][1])
        self.assertEqual(([60], {60: 4}), (e["ordinals"], e["choices"]))
        longest = L.decode(LONGEST)
        self.assertEqual(list(range(464, 480)), longest["ordinals"])
        self.assertEqual({k: k - 464 for k in range(464, 480)}, longest["choices"])

    def test_examples_are_published_in_list_format(self):
        doc = FORMAT_DOC.read_text(encoding="utf-8")
        for want_hex, want_code, want_raw in EXAMPLES.values():
            for text in (want_hex, want_code, want_raw):
                self.assertIn("`" + text + "`", doc)
        self.assertIn(LONGEST, doc)
        for code, error, _ in L.must_fail():
            self.assertIn("`" + code + "`", doc, code)

    def test_typed_forms_read_as_b(self):
        for typed in ["do-082g-21bd", " do 082g 21bd ", "082G21BD", "DO-O82G-21BD", "DO_082G_21BD",
                      "\ufeffdo\u00a0082g\u300021bd", "do\t082g\n21bd", "DO\u200b082G21BD"]:
            self.assertEqual("082G21BD", L.decode(typed)["raw"], repr(typed))
        # I and L read as 1.
        self.assertEqual("082G21BD", L.decode("082G2IBD")["raw"])
        self.assertEqual("082G21BD", L.decode("082g2lbd")["raw"])

    def test_check_values(self):
        self.assertEqual(0xF4, L.crc8(b"123456789"))
        self.assertEqual(0xD5, L.list_crc(b"123456789"))


class MustFail(unittest.TestCase):
    def test_must_fail_codes(self):
        for code, error, why in L.must_fail():
            with self.subTest(why=why):
                self.assertEqual(error, L.error_of(code))

    def test_version_1_codes_from_list_format_version_1_are_refused(self):
        # Every section 7 code and the longest code from version 1 (2 Dec revision).
        for code in ["DO-0400-0M8", "DO-0410-A18N", "DO-0450-0000-0000-0000-12ZG", "DO-0450-0000-0000-0000-23VG",
                     "04500000000000000000000000000000000000000000000000000000000000000000000000000000000"
                     "000000000000000000080NG"]:
            self.assertNotEqual("ok", L.error_of(code), code)
        self.assertEqual("old", L.error_of("DO-0410-A18N"))

    def test_a_newer_version_needs_a_newer_do(self):
        code = L.framed([3, 0, 0])
        with self.assertRaises(L.ListCodeError) as raised:
            L.decode(code)
        self.assertEqual(("version", 3), (raised.exception.error, raised.exception.version))

    def test_empty_chars_short(self):
        self.assertEqual("empty", L.error_of(" do- "))
        self.assertEqual("chars", L.error_of("082G21BU"))
        self.assertEqual("short", L.error_of("0800"))

    def test_appending_zeros_never_reads(self):
        rows, _ = L.examples()
        for _, _, _, raw in rows:
            for extra in ["0", "00", "000", "0000"]:
                self.assertNotEqual("ok", L.error_of(raw + extra), raw + extra)


class Encoder(unittest.TestCase):
    def test_round_trip_random_lists(self):
        rnd = random.Random(17)
        for _ in range(2000):
            ordinals = sorted(rnd.sample(range(0, 480), rnd.randint(0, 12)))
            areas = [a for a in L.AREA_BITS if rnd.random() < 0.3]
            choices = {k: rnd.randint(0, 127) for k in ordinals if rnd.random() < 0.4}
            raw = L.encode(areas, ordinals, choices)
            got = L.decode(L.format_code(raw))
            self.assertEqual((areas, ordinals, choices), (got["areas"], got["ordinals"], got["choices"]))

    def test_encoder_refuses_bad_lists(self):
        with self.assertRaises(ValueError):
            L.encode_payload(ordinals=[480])
        with self.assertRaises(ValueError):
            L.encode_payload(ordinals=[-1])
        with self.assertRaises(ValueError):
            L.encode_payload(ordinals=[0], choices={1: 2})
        with self.assertRaises(ValueError):
            L.encode_payload(ordinals=[0], choices={0: 128})
        # 17 choices with a full bitmap is 98 bytes: too long.
        with self.assertRaises(ValueError):
            L.encode_payload(ordinals=list(range(463, 480)), choices={k: 1 for k in range(463, 480)})

    def test_encoder_drops_trailing_zero_bytes_and_sorts_choices(self):
        self.assertEqual(L.encode_payload(ordinals=[2, 0], choices={2: 1, 0: 4}),
                         L.encode_payload(ordinals=[0, 2], choices={0: 4, 2: 1}))
        self.assertEqual(1, L.encode_payload(ordinals=[7])[2])
        self.assertEqual(2, L.encode_payload(ordinals=[8])[2])


class Choices(unittest.TestCase):
    def setUp(self):
        table = json.loads((HERE / "frequencies.json").read_text(encoding="utf-8"))
        self.keys = [row["key"] for row in table["frequencies"]]

    def test_choice_key_falls_back_to_the_default(self):
        choices = ["month", "3months", "6months", "year"]
        self.assertEqual("3months", L.choice_key(4, choices, "month", self.keys))
        self.assertEqual("month", L.choice_key(None, choices, "month", self.keys))
        # Known key, not among the item's choices.
        self.assertEqual("month", L.choice_key(0, choices, "month", self.keys))
        # An index the table does not know (a newer website).
        self.assertEqual("month", L.choice_key(127, choices, "month", self.keys))
        self.assertEqual("month", L.choice_key(len(self.keys), choices, "month", self.keys))

    def test_frequency_table_matches_the_spec(self):
        self.assertEqual(["week", "2weeks", "month", "2months", "3months", "4months", "6months", "year",
                          "2years", "3years", "5years", "10years"], self.keys[:12])
        self.assertLessEqual(len(self.keys), 128)


if __name__ == "__main__":
    unittest.main(verbosity=1)
