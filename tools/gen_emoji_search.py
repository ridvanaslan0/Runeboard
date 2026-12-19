#!/usr/bin/env python3
"""Build the offline, per-language emoji keyword tables used by in-panel search.

Sources:
  * app/src/main/resources/emoji.txt (order of the bundled emoji list)
  * Unicode CLDR annotations (cldr-annotations-full, Unicode License V3)

Each output file has one line per emoji in emoji.txt order. A line is a
space-separated list of folded search words for that emoji. Languages missing
from CLDR, and individual emoji missing from a language, fall back to English.

Usage: python tools/gen_emoji_search.py
"""
from __future__ import annotations

import concurrent.futures
import io
import json
import re
import sys
import unicodedata
import urllib.request
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
LANGUAGES_KT = ROOT / "app/src/main/java/com/runeboard/keyboard/core/Languages.kt"
EMOJI_TXT = ROOT / "app/src/main/resources/emoji.txt"
OUT_DIR = ROOT / "app/src/main/assets/emoji_search"

CLDR_URL = "https://cdn.jsdelivr.net/npm/cldr-annotations-full@latest/annotations/{}/annotations.json"

# App locale -> CLDR locale, for languages CLDR ships under a different tag.
LOCALE_OVERRIDES = {
    "zh_cn": "zh",
    "zh_tw": "zh-Hant",
    "pt_br": "pt",
    "tl": "fil",
}
# No usable CLDR annotation bundle; the generated files use English keywords.
FALLBACK_ONLY = {"ckb", "eo", "bo"}

SKIN_TONES = range(0x1F3FB, 0x1F400)
# Same letter substitutions as TextSearch.fold in the app.
FOLD_LETTERS = {
    "ı": "i", "ß": "ss", "æ": "ae", "œ": "oe", "ø": "o",
    "đ": "d", "ð": "d", "ł": "l", "þ": "th",
}
MARK_CATEGORIES = ("Mn", "Mc", "Me")


def fold(text: str) -> list[str]:
    """Fold and tokenize exactly like TextSearch.fold in core/Search.kt.

    Combining vowel signs and diacritics are dropped, not treated as word
    boundaries, so scripts such as Devanagari, Tamil, Thai or Khmer stay whole
    words and match the same folding done on the typed query.
    """
    lower = unicodedata.normalize("NFD", text.lower())
    out: list[str] = []
    for ch in lower:
        mapped = FOLD_LETTERS.get(ch)
        if mapped is not None:
            out.append(mapped)
            continue
        category = unicodedata.category(ch)
        if category in MARK_CATEGORIES:
            continue
        if category[0] == "L" or category == "Nd":
            out.append(ch)
        else:
            out.append(" ")
    return "".join(out).split()


def normalize_emoji(value: str) -> str:
    out: list[str] = []
    for ch in value:
        cp = ord(ch)
        if cp in (0xFE0F, 0x0000) or cp in SKIN_TONES or ch in ("~", "^"):
            continue
        out.append(ch)
    return "".join(out)


def words_in(text: str) -> list[str]:
    cleaned = text.replace("\u200d", " ").replace("\ufe0f", " ")
    return fold(cleaned)


def read_languages() -> list[tuple[str, str]]:
    source = io.open(LANGUAGES_KT, encoding="utf-8").read()
    codes = re.findall(r'code = "([^"]+)"', source)
    locales = re.findall(r'locale = "([^"]+)"', source)
    if len(codes) != len(locales):
        raise SystemExit("Could not pair language codes with locales")
    return list(zip(codes, locales))


def read_emoji_items() -> list[str]:
    lines = io.open(EMOJI_TXT, encoding="utf-8").read().splitlines()
    items: list[str] = []
    for line in lines[1::2]:
        items.extend(line.split(" "))
    return items


def fetch_annotations(locale: str) -> dict[str, list[str]] | None:
    try:
        with urllib.request.urlopen(CLDR_URL.format(locale), timeout=45) as response:
            payload = json.load(response)
        table = payload.get("annotations", {}).get("annotations", {})
        if not table:
            return None
        result: dict[str, list[str]] = {}
        for raw_key, entry in table.items():
            key = normalize_emoji(raw_key)
            if not key:
                continue
            words: list[str] = []
            for phrase in entry.get("default", []):
                words.extend(words_in(phrase))
            if words:
                existing = result.setdefault(key, [])
                for word in words:
                    if word not in existing:
                        existing.append(word)
        return result or None
    except Exception as exc:  # noqa: BLE001 - a missing locale falls back to English
        print(f"  {locale}: {exc}", file=sys.stderr)
        return None


def build() -> None:
    languages = read_languages()
    items = read_emoji_items()
    keys = [normalize_emoji(item) for item in items]

    cldr_locales = sorted({
        LOCALE_OVERRIDES.get(code, locale)
        for code, locale in languages
        if code not in FALLBACK_ONLY
    } | {"en"})

    print(f"Downloading {len(cldr_locales)} CLDR annotation bundles...")
    annotations: dict[str, dict[str, list[str]] | None] = {}
    with concurrent.futures.ThreadPoolExecutor(max_workers=16) as pool:
        futures = {pool.submit(fetch_annotations, loc): loc for loc in cldr_locales}
        for future in concurrent.futures.as_completed(futures):
            loc = futures[future]
            annotations[loc] = future.result()
    english = annotations.get("en") or {}
    if not english:
        raise SystemExit("English CLDR annotations could not be downloaded")

    OUT_DIR.mkdir(parents=True, exist_ok=True)
    covered = 0
    for code, locale in languages:
        loc = LOCALE_OVERRIDES.get(code, locale)
        local = {} if code in FALLBACK_ONLY else (annotations.get(loc) or {})
        lines: list[str] = []
        hits = 0
        for key in keys:
            words = list(local.get(key, ()))
            if not words:
                words = list(english.get(key, ()))
            if words:
                hits += 1
            lines.append(" ".join(words))
        (OUT_DIR / f"{code}.txt").write_text("\n".join(lines) + "\n", encoding="utf-8")
        covered += hits
        print(f"  {code}: {hits}/{len(keys)} emoji keywords")
    print(f"Wrote {len(languages)} files to {OUT_DIR} (avg {covered / len(languages):.0f} covered)")


if __name__ == "__main__":
    build()
