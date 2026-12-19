#!/usr/bin/env python3
"""
বাংলা ডিকশনারি কম্পাইলার: টেক্সট শব্দতালিকা -> কম্প্যাক্ট বাইনারি (words_bn.dict)

ইনপুট (UTF-8, প্রতি লাইনে একটি শব্দ):
  word                -> লাইনের ক্রমই ফ্রিকোয়েন্সি ক্রম (আগে = বেশি জনপ্রিয়)
  word<TAB>count      -> সংখ্যা সহ (অথবা "word count" স্পেস দিয়ে)

ব্যবহার:
  python3 tools/build_dictionary.py tools/seed_words.txt app/src/main/assets/words_bn.dict
  python3 tools/build_dictionary.py big_list.tsv out.dict --min-count 3 --max-words 300000
  python3 tools/build_dictionary.py --verify app/src/main/assets/words_bn.dict

ফাইল ফরম্যাট (v1, সব সংখ্যা big-endian):
  "BNDI" | version(1 byte)=1 | count(int32) | totalBytes(int32)
  তারপর count সংখ্যক এন্ট্রি, UTF-8 বাইট ক্রমে সাজানো:
    varint sharedPrefixBytes | varint suffixBytes | suffix | freq(1 byte, 1..255)
"""
import argparse
import math
import re
import struct
import sys
import unicodedata

BN_ONLY = re.compile(r'^[\u0980-\u09FF]+$')


def varint(n: int) -> bytes:
    out = bytearray()
    while True:
        b = n & 0x7F
        n >>= 7
        if n:
            out.append(b | 0x80)
        else:
            out.append(b)
            break
    return bytes(out)


def read_input(path):
    entries = []          # (word, count or None)
    with open(path, encoding='utf-8') as f:
        for line in f:
            line = line.strip()
            if not line:
                continue
            parts = re.split(r'[\t ]+', line)
            word = unicodedata.normalize('NFC', parts[0])
            count = None
            if len(parts) > 1 and parts[1].isdigit():
                count = int(parts[1])
            entries.append((word, count))
    return entries


def build(entries, min_count=1, max_words=None):
    has_counts = any(c is not None for _, c in entries)
    merged = {}           # word -> (count, firstRank)
    for rank, (w, c) in enumerate(entries):
        if not (2 <= len(w) <= 30) or not BN_ONLY.match(w):
            continue
        if has_counts:
            c = c if c is not None else 1
            if c < min_count:
                continue
            old = merged.get(w)
            merged[w] = ((old[0] if old else 0) + c, old[1] if old else rank)
        elif w not in merged:
            merged[w] = (1, rank)

    words = list(merged.items())
    if has_counts:
        words.sort(key=lambda kv: -kv[1][0])
    else:
        words.sort(key=lambda kv: kv[1][1])
    if max_words:
        words = words[:max_words]

    n = len(words)
    freq = {}
    if has_counts:
        maxc = max(c for _, (c, _) in words) if words else 1
        for w, (c, _) in words:
            if maxc <= 1:
                f = 128
            else:
                f = 1 + round(254 * math.log(max(c, 1)) / math.log(maxc))
            freq[w] = max(1, min(255, f))
    else:
        for rank, (w, _) in enumerate(words):
            f = 255 - int(254 * math.log(rank + 1) / math.log(n + 1)) if n > 0 else 255
            freq[w] = max(1, min(255, f))

    ordered = sorted(freq.keys(), key=lambda w: w.encode('utf-8'))
    body = bytearray()
    total = 0
    prev = b''
    for w in ordered:
        b = w.encode('utf-8')
        shared = 0
        m = min(len(prev), len(b))
        while shared < m and prev[shared] == b[shared]:
            shared += 1
        suffix = b[shared:]
        body += varint(shared) + varint(len(suffix)) + suffix + bytes([freq[w]])
        total += len(b)
        prev = b
    header = b'BNDI' + bytes([1]) + struct.pack('>ii', len(ordered), total)
    return header + bytes(body), len(ordered)


def decode(blob):
    assert blob[:4] == b'BNDI' and blob[4] == 1, 'bad header'
    count, total = struct.unpack('>ii', blob[5:13])
    pos = 13
    out = []
    prev = b''
    total_check = 0

    def rv():
        nonlocal pos
        r = 0
        shift = 0
        while True:
            b = blob[pos]
            pos += 1
            r |= (b & 0x7F) << shift
            if not (b & 0x80):
                return r
            shift += 7

    for _ in range(count):
        shared = rv()
        sl = rv()
        word = prev[:shared] + blob[pos:pos + sl]
        pos += sl
        f = blob[pos]
        pos += 1
        out.append((word.decode('utf-8'), f))
        total_check += len(word)
        prev = word
    assert total_check == total, 'total bytes mismatch'
    assert pos == len(blob), 'trailing bytes'
    return out


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('input')
    ap.add_argument('output', nargs='?')
    ap.add_argument('--min-count', type=int, default=1)
    ap.add_argument('--max-words', type=int, default=None)
    ap.add_argument('--verify', action='store_true', help='input হিসেবে .dict ফাইল পড়ে যাচাই করে')
    a = ap.parse_args()

    if a.verify:
        words = decode(open(a.input, 'rb').read())
        print(f'OK: {len(words)} শব্দ, সাজানো: {all(words[i][0].encode() < words[i+1][0].encode() for i in range(len(words)-1))}')
        return
    if not a.output:
        ap.error('output লাগবে')
    blob, n = build(read_input(a.input), a.min_count, a.max_words)
    open(a.output, 'wb').write(blob)
    decode(blob)  # round-trip যাচাই
    print(f'{n} শব্দ -> {a.output} ({len(blob)} বাইট)')


if __name__ == '__main__':
    sys.exit(main())
