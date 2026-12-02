#!/usr/bin/env python3
"""Reference encoder and decoder for the "My list" code, version 2 (docs/web/LIST-FORMAT.md).

The website (web/src/lib/listcode.js) and the app (catalogue/ListCode.kt) implement the
same format; this file is the independent check both are tested against. Run the tests:

    python3 docs/catalogue/test_listcode_v2.py

Print the section 7 examples (as LIST-FORMAT.md shows them):

    python3 docs/catalogue/listcode_v2.py --examples

Standard library only. No catalogue knowledge: frequency choices are carried as indexes
into docs/catalogue/frequencies.json, and falling back to an item's default for an unknown
or invalid index is the reader's job (see choice_key).
"""

import sys

FORMAT_VERSION = 2

# Section 2: bit 0 home ... bit 7 digital.
AREA_BITS = ["home", "renter", "car", "kids", "pets", "health", "money", "digital"]

CROCKFORD = "0123456789ABCDEFGHJKMNPQRSTVWXYZ"

# Section 2: the longest payload, CRC included, and so the longest code (96 * 8 / 5, rounded up).
MAX_PAYLOAD_BYTES = 96
MAX_CODE_CHARS = (MAX_PAYLOAD_BYTES * 8 + 4) // 5  # 154
# Section 2: the item bitmap is at most 60 bytes, so ordinals run 0 to 479.
MAX_BITMAP_BYTES = 60
MAX_ORDINAL = MAX_BITMAP_BYTES * 8 - 1  # 479
# Section 2: a choice is a 9-bit ordinal and a 7-bit frequency index.
MAX_FREQUENCY_INDEX = 127

# Section 3: characters ignored when reading a typed code (JavaScript's \s plus U+200B),
# besides "-" and "_".
IGNORED = set(
    [chr(c) for c in range(0x09, 0x0E)]
    + [" ", "\u00a0", "\u1680"]
    + [chr(c) for c in range(0x2000, 0x200C)]
    + ["\u2028", "\u2029", "\u202f", "\u205f", "\u3000", "\ufeff", "-", "_"]
)

# Why a code would not read. Every one of these shows "That code didn't work; check it and
# try again", except "version", which means the code needs a newer version of Do.
ERRORS = ("empty", "long", "chars", "noncanonical", "short", "crc", "old", "version", "format")


class ListCodeError(ValueError):
    def __init__(self, error, version=None):
        super().__init__(error)
        self.error = error
        self.version = version


def crc8(data):
    """Plain CRC-8: polynomial 0x07, init 0x00, no reflection, no final xor."""
    crc = 0
    for b in data:
        crc ^= b & 0xFF
        for _ in range(8):
            crc = ((crc << 1) ^ 0x07) & 0xFF if crc & 0x80 else (crc << 1) & 0xFF
    return crc


def list_crc(body):
    """Section 2: CRC-8 over one leading length byte (len(body), not sent) and the body."""
    return crc8(bytes([len(body) & 0xFF]) + bytes(body))


def base32_encode(data):
    out = []
    buffer = bits = 0
    for b in data:
        buffer = (buffer << 8) | b
        bits += 8
        while bits >= 5:
            bits -= 5
            out.append(CROCKFORD[(buffer >> bits) & 31])
        buffer &= (1 << bits) - 1
    if bits:
        out.append(CROCKFORD[(buffer << (5 - bits)) & 31])
    return "".join(out)


def base32_decode(text):
    """Clean base32 to bytes, or None on a character outside the alphabet. Leftover bits are dropped."""
    out = bytearray()
    buffer = bits = 0
    for ch in text:
        v = CROCKFORD.find(ch)
        if v < 0:
            return None
        buffer = (buffer << 5) | v
        bits += 5
        if bits >= 8:
            bits -= 8
            out.append((buffer >> bits) & 0xFF)
        buffer &= (1 << bits) - 1
    return bytes(out)


def encode_payload(areas=(), ordinals=(), choices=None):
    """Payload bytes for a list.

    areas: area ids (unknown ones ignored). ordinals: item numbers 0 to 479.
    choices: {ordinal: frequency index 0 to 127} for items on the list whose choice is not
    the default (the caller leaves defaults out). Raises ValueError for a bad ordinal or
    index, a choice for an item not on the list, or a payload over 96 bytes.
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
        index = choices[k]
        if k not in on_list:
            raise ValueError(f"choice for ordinal {k}, which is not on the list")
        if not isinstance(index, int) or isinstance(index, bool) or not 0 <= index <= MAX_FREQUENCY_INDEX:
            raise ValueError(f"bad frequency index {index!r}")
        word = (k << 7) | index
        tail += [word >> 8, word & 0xFF]
    body = [FORMAT_VERSION, area_byte, len(bitmap)] + bitmap + tail
    if len(body) + 1 > MAX_PAYLOAD_BYTES:
        raise ValueError(f"list too long: {len(body) + 1} bytes, at most {MAX_PAYLOAD_BYTES}")
    return bytes(body + [list_crc(body)])


def decode_payload(data):
    """Reads payload bytes. Returns {version, areas, ordinals, choices} or raises ListCodeError.

    choices is {ordinal: frequency index}, smallest ordinal first. Checks, in order: length
    (4 to 96 bytes), CRC, version (1 or lower is "old", above 2 is "version"), then the
    structure ("format"): the bitmap length is at most 60 and fits, the bitmap's last byte
    is not zero, the choice bytes come in pairs, sorted by ordinal with no repeats, and each
    names an item on the list.
    """
    if len(data) < 4:
        raise ListCodeError("short")
    if len(data) > MAX_PAYLOAD_BYTES:
        raise ListCodeError("long")
    body = data[:-1]
    if list_crc(body) != data[-1]:
        raise ListCodeError("crc")
    version = body[0]
    if version < FORMAT_VERSION:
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
    if len(tail) % 2:
        raise ListCodeError("format")
    choices = {}
    last = -1
    on_list = set(ordinals)
    for i in range(0, len(tail), 2):
        word = (tail[i] << 8) | tail[i + 1]
        k, index = word >> 7, word & 0x7F
        if k <= last or k not in on_list:
            raise ListCodeError("format")
        choices[k] = index
        last = k
    areas = [a for bit, a in enumerate(AREA_BITS) if area_byte & (1 << bit)]
    return {"version": version, "areas": areas, "ordinals": ordinals, "choices": choices}


def normalise(typed):
    """Section 3: drop ignored characters, upper case, drop a leading DO, map I L to 1 and O to 0."""
    s = "".join(ch for ch in str(typed or "") if ch not in IGNORED).upper()
    if s.startswith("DO"):
        s = s[2:]
    return s.replace("I", "1").replace("L", "1").replace("O", "0")


def decode(typed):
    """Reads a typed or linked code: decode_payload's result plus "raw" (the clean code)."""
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
    """The code without "DO-" and dashes, as carried in links."""
    return base32_encode(encode_payload(areas, ordinals, choices))


def format_code(raw):
    """"DO-" plus groups of 4 characters joined by "-"."""
    return "-".join(["DO"] + [raw[i:i + 4] for i in range(0, len(raw), 4)])


def choice_key(index, item_choices, default, frequency_keys):
    """Section 5: the frequency key to use for one item. index is what the code carried
    (None when it carried nothing). An index the table does not know, or a key that is not
    among the item's choices, falls back to the item's default, quietly."""
    if index is None or not 0 <= index < len(frequency_keys):
        return default
    key = frequency_keys[index]
    return key if key in item_choices else default


# ---- Section 7 examples -------------------------------------------------------------------

def examples():
    """The section 7 examples: (label, list description, payload bytes, raw code)."""
    longest_ordinals = list(range(464, 480))
    rows = [
        ("(a)", "Empty list, no areas", [], [], {}),
        ("(b)", "Ordinals 0 (`home-smoke-alarm-test`) and 2 (`home-safety-switch-test`), areas home and car, no choices",
         ["home", "car"], [0, 2], {}),
        ("(c)", "As (b), with ordinal 0 set to `3months` (index 4; its default is `month`)",
         ["home", "car"], [0, 2], {0: 4}),
        ("(d)", "Highest live ordinal, 59 (`digital-account-recovery`), set to `2years` (index 8; its default is `year`), no areas",
         [], [59], {59: 8}),
        ("(e)", "Highest ordinal of all, 60 (`renter-smoke-alarm-test`, retired, so the reader ignores it and its choice), set to `3months` (index 4)",
         [], [60], {60: 4}),
    ]
    out = []
    for label, text, areas, ordinals, choices in rows:
        payload = encode_payload(areas, ordinals, choices)
        out.append((label, text, payload, base32_encode(payload)))
    longest = encode_payload([], longest_ordinals, {k: k - 464 for k in longest_ordinals})
    return out, longest


def framed(body):
    """The raw code for a payload body with its correct check byte added."""
    return base32_encode(bytes(body + [list_crc(body)]))


def must_fail():
    """Codes that must not read: (code, error, why). The tests check each error."""
    rows, longest = examples()
    b = rows[1][3]
    last = "Y" if b[-1] == "Z" else "Z"
    return [
        ("0410A18N", "old", "A version 1 code (the version 1 example (b)): good check byte, version byte 1"),
        (framed([1, 0, 0]), "old", "The shortest version 1 shape (version byte 1, good check byte)"),
        (b[:-1] + last, "crc", "(b) with its last character changed: wrong check byte"),
        (b + "0", "noncanonical", "(b) plus `0`: 5 leftover bits"),
        (b + "00", "crc", "(b) plus `00`: decodes canonically to 6 bytes, check byte fails"),
        (framed([2, 5, 1, 1, 1, 4]), "format",
         "A choice for an item not on the list: only ordinal 0 is on the list; the choice names ordinal 2"),
        (framed([2, 5, 1, 5, 1, 4, 0, 4]), "format", "Choices not sorted: ordinal 2's choice before ordinal 0's"),
        (framed([2, 5, 1, 5, 0, 4, 0, 6]), "format", "A repeated choice: ordinal 0 twice"),
        (framed([2, 5, 2, 5, 0]), "format", "Bitmap length not minimal: its last byte is zero"),
        (framed([2, 5, 8, 5]), "format", "Bitmap length 8, but only 1 bitmap byte follows"),
        (framed([2, 5, 1, 5, 0]), "format", "An odd number of choice bytes"),
        (framed([2, 0, 61] + [0] * 60 + [1]), "format", "Bitmap length 61, over the limit of 60"),
        (base32_encode(longest) + "0", "long", "155 characters: the longest valid code plus `0`, refused before decoding"),
    ]


def error_of(code):
    """The error a code gives, or "ok"."""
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
    for label, _, payload, _ in rows:
        print(f"CRC input {label}: `{_hex(bytes([len(payload) - 1]) + payload[:-1])}`")
    print()
    print("Must fail:")
    for code, expected, why in must_fail():
        print(f"| `{code}` | {error_of(code)} (expected {expected}) | {why} |")
    print()
    print(f"Longest: {len(longest)} bytes, {len(base32_encode(longest))} chars")
    print(_hex(longest))
    print(base32_encode(longest))


if __name__ == "__main__":
    if "--examples" in sys.argv:
        print_examples()
    else:
        print(__doc__)
