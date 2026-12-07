#!/usr/bin/env python3
"""Reference encoder and decoder for the "My list" code, version 3 (Spec 21, a draft).

Version 3 is version 2 (listcode_v2.py, docs/web/LIST-FORMAT.md) with one change: a
frequency choice carries the interval itself ("every N days, weeks, months or years")
instead of an index into docs/catalogue/frequencies.json, so a person can pick any interval
on the website. Everything else (areas, bitmap, CRC, base32, typed forms, limits) is the
same, and is reused from listcode_v2.py.

    python3 docs/catalogue/test_listcode_v3.py
    python3 docs/catalogue/listcode_v3.py --examples

Standard library only.
"""

import sys
import pathlib

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))

import listcode_v2 as V2  # noqa: E402
from listcode_v2 import (  # noqa: E402
    AREA_BITS, MAX_PAYLOAD_BYTES, MAX_BITMAP_BYTES, MAX_ORDINAL, MAX_CODE_CHARS,
    ListCodeError, list_crc, base32_encode, base32_decode, normalise, format_code,
)

FORMAT_VERSION = 3

# A choice is 3 bytes: a 24-bit big-endian word, ordinal * 512 + unit * 128 + every.
# The top 6 bits are always 0 (ordinals stop at 479).
UNITS = ["DAY", "WEEK", "MONTH", "YEAR"]
MIN_EVERY = 1
MAX_EVERY = 99
CHOICE_BYTES = 3


def encode_payload(areas=(), ordinals=(), choices=None):
    """Payload bytes for a version 3 list.

    choices: {ordinal: (every, unit)} for items on the list whose interval is not their
    default (the caller leaves defaults out). every is 1 to 99; unit is DAY, WEEK, MONTH or
    YEAR. Raises ValueError for a bad ordinal, every or unit, a choice for an item not on the
    list, or a payload over 96 bytes.
    """
    choices = dict(choices or {})
    area_byte = 0
    for area in areas:
        if area in AREA_BITS:
            area_byte |= 1 << AREA_BITS.index(area)
    bitmap = []
    on_list = set()
    for k in ordinals:
        if not isinstance(k, int) or isinstance(k, bool) or not 0 <= k <= MAX_ORDINAL:
            raise ValueError(f"bad ordinal {k!r}")
        while len(bitmap) <= k >> 3:
            bitmap.append(0)
        bitmap[k >> 3] |= 1 << (k & 7)
        on_list.add(k)
    while bitmap and bitmap[-1] == 0:
        bitmap.pop()
    tail = []
    for k in sorted(choices):
        every, unit = choices[k]
        if k not in on_list:
            raise ValueError(f"choice for ordinal {k}, which is not on the list")
        if not isinstance(every, int) or isinstance(every, bool) or not MIN_EVERY <= every <= MAX_EVERY:
            raise ValueError(f"bad every {every!r}")
        if unit not in UNITS:
            raise ValueError(f"bad unit {unit!r}")
        word = k * 512 + UNITS.index(unit) * 128 + every
        tail += [word >> 16, (word >> 8) & 0xFF, word & 0xFF]
    body = [FORMAT_VERSION, area_byte, len(bitmap)] + bitmap + tail
    if len(body) + 1 > MAX_PAYLOAD_BYTES:
        raise ValueError(f"list too long: {len(body) + 1} bytes, at most {MAX_PAYLOAD_BYTES}")
    return bytes(body + [list_crc(body)])


def decode_payload(data):
    """Reads version 2 or version 3 payload bytes.

    Version 2 payloads are read by listcode_v2 and keep its result ({ordinal: frequency
    index}). Version 3 returns {version, areas, ordinals, choices} with choices
    {ordinal: (every, unit)}. Version 1 or lower is "old"; 4 or more is "version" (needs a
    newer Do). Version 3 structure checks ("format"): as version 2, but the choice bytes come
    in threes, the top 6 bits of each word are 0, and every is 1 to 99.
    """
    if len(data) < 4:
        raise ListCodeError("short")
    if len(data) > MAX_PAYLOAD_BYTES:
        raise ListCodeError("long")
    body = data[:-1]
    if list_crc(body) != data[-1]:
        raise ListCodeError("crc")
    version = body[0]
    if version == 2:
        return V2.decode_payload(data)
    if version < 2:
        raise ListCodeError("old", version)
    if version > FORMAT_VERSION:
        raise ListCodeError("version", version)
    area_byte, length = body[1], body[2]
    if length > MAX_BITMAP_BYTES or 3 + length > len(body):
        raise ListCodeError("format")
    bitmap = body[3:3 + length]
    if length and bitmap[-1] == 0:
        raise ListCodeError("format")
    ordinals = [i * 8 + bit for i, b in enumerate(bitmap) for bit in range(8) if b & (1 << bit)]
    tail = body[3 + length:]
    if len(tail) % CHOICE_BYTES:
        raise ListCodeError("format")
    choices = {}
    last = -1
    on_list = set(ordinals)
    for i in range(0, len(tail), CHOICE_BYTES):
        word = (tail[i] << 16) | (tail[i + 1] << 8) | tail[i + 2]
        k, unit, every = word >> 9, (word >> 7) & 3, word & 0x7F
        if word >> 18 or k <= last or k not in on_list or not MIN_EVERY <= every <= MAX_EVERY:
            raise ListCodeError("format")
        choices[k] = (every, UNITS[unit])
        last = k
    areas = [a for bit, a in enumerate(AREA_BITS) if area_byte & (1 << bit)]
    return {"version": version, "areas": areas, "ordinals": ordinals, "choices": choices}


def decode(typed):
    """Reads a typed or linked code of version 2 or 3: decode_payload's result plus "raw"."""
    raw = normalise(typed)
    if not raw:
        raise ListCodeError("empty")
    if len(raw) > MAX_CODE_CHARS:
        raise ListCodeError("long")
    data = base32_decode(raw)
    if data is None:
        raise ListCodeError("chars")
    if base32_encode(data) != raw:
        raise ListCodeError("noncanonical")
    result = decode_payload(data)
    result["raw"] = raw
    return result


def encode(areas=(), ordinals=(), choices=None):
    return base32_encode(encode_payload(areas, ordinals, choices))


# ---- Spec 21 examples ---------------------------------------------------------------------

def examples():
    """(label, description, payload, raw) for the Spec 21 examples, and the longest code."""
    rows = [
        ("(f)", "As version 2's (b) (ordinals 0 and 2, areas home and car), with ordinal 0 set to every 10 days",
         ["home", "car"], [0, 2], {0: (10, "DAY")}),
        ("(g)", "As (f), with ordinal 0 every 4 months and ordinal 2 every 3 weeks",
         ["home", "car"], [0, 2], {0: (4, "MONTH"), 2: (3, "WEEK")}),
        ("(h)", "Ordinal 149, every 99 years, no areas (largest every; a high ordinal)",
         [], [149], {149: (99, "YEAR")}),
        ("(i)", "Version 3 with no choices at all (an encoder uses version 2 for this list, but a reader accepts it)",
         ["home", "car"], [0, 2], {}),
    ]
    out = []
    for label, text, areas, ordinals, choices in rows:
        payload = encode_payload(areas, ordinals, choices)
        out.append((label, text, payload, base32_encode(payload)))
    # The longest: ordinals 470 to 479 (no areas), each with a choice: 3 + 60 + 30 + 1 = 94 bytes.
    longest_ordinals = list(range(470, 480))
    longest = encode_payload([], longest_ordinals, {k: (k - 469, UNITS[k % 4]) for k in longest_ordinals})
    return out, longest


def framed(body):
    return base32_encode(bytes(body + [list_crc(body)]))


def must_fail():
    """Version 3 codes that must not read: (code, error, why)."""
    return [
        (framed([3, 5, 1, 5, 0, 0, 0]), "format", "every 0 (ordinal 0, unit DAY)"),
        (framed([3, 5, 1, 5, 0, 0, 100]), "format", "every 100, over 99"),
        (framed([3, 5, 1, 5, 0x04, 0x00, 0x0A]), "format", "the top 6 bits of the word are not 0 (word 0x04000a)"),
        (framed([3, 5, 1, 5, 0, 0x00, 0x0A, 0x01]), "format", "choice bytes not in threes (4 bytes)"),
        (framed([3, 5, 1, 1, 0x04, 0x00, 0x0A]), "format", "a choice for ordinal 2, which is not on the list"),
        (framed([3, 5, 1, 5, 0x04, 0x01, 0x83, 0x00, 0x01, 0x0A]), "format", "choices not sorted: ordinal 2 before ordinal 0"),
        (framed([3, 5, 1, 5, 0, 0, 0x0A, 0, 0, 0x0B]), "format", "ordinal 0 twice"),
        (framed([4, 0, 0]), "version", "version 4: needs a newer version of Do (not a bad code)"),
    ]


def error_of(code):
    try:
        decode(code)
        return "ok"
    except ListCodeError as error:
        return error.error


def _hex(data):
    return " ".join(f"{b:02x}" for b in data)


def print_examples():
    rows, longest = examples()
    print("| | List | Payload bytes | Code | Raw (links) |")
    print("| --- | --- | --- | --- | --- |")
    for label, text, payload, raw in rows:
        print(f"| {label} | {text} | `{_hex(payload)}` | `{format_code(raw)}` | `{raw}` |")
    print()
    print("| Code | Error | Why |")
    print("| --- | --- | --- |")
    for code, expected, why in must_fail():
        print(f"| `{code}` | {error_of(code)} | {why} |")
    print()
    print(f"Longest: {len(longest)} bytes, {len(base32_encode(longest))} characters")
    print(_hex(longest))
    print(base32_encode(longest))


if __name__ == "__main__":
    if "--examples" in sys.argv:
        print_examples()
    else:
        print(__doc__)
