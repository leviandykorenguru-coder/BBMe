#!/usr/bin/env python3
"""Convert an M3U playlist into BBMe's compact TV channel asset.

The converter keeps every named channel, expands entries that contain more than
one direct URL, preserves request headers used by ordinary HLS/DASH streams,
and merges the tested channels already shipped by BBMe. DRM keys, bearer
tokens from #EXTHTTP, and commented-out URLs are deliberately not copied.
"""

from __future__ import annotations

import argparse
import html
import json
import re
from collections import defaultdict
from pathlib import Path
from urllib.parse import parse_qsl


ATTRIBUTE_RE = re.compile(r'([\w-]+)="([^"]*)"')
URL_RE = re.compile(r"https?://\S+", re.IGNORECASE)
EXCLUDED_CHANNELS = {"DONASI"}


KNOWN_CHANNELS: tuple[tuple[str, re.Pattern[str]], ...] = (
    ("TVRI Nasional", re.compile(r"^TVRI(?:\s+NASIONAL)?(?:\s+(?:HD|FHD|SD))?(?:\s+\d+)?$", re.I)),
    ("TVRI Sport", re.compile(r"^TVRI\s+SPORTS?(?:\s+(?:HD|FHD|SD))?(?:\s+\d+)?$", re.I)),
    ("TVRI World", re.compile(r"^TVRI\s+WORLD(?:\s+(?:HD|FHD|SD))?(?:\s+\d+)?$", re.I)),
    ("Trans 7", re.compile(r"^TRANS\s*7(?:\s+(?:HD|FHD|SD))?(?:\s+\d+)?$", re.I)),
    ("Trans TV", re.compile(r"^TRANS\s*TV(?:\s+(?:HD|FHD|SD))?(?:\s+\d+)?$", re.I)),
    ("CNN Indonesia", re.compile(r"^CNN\s+INDONESIA(?:\s+(?:HD|FHD|SD))?(?:\s+\d+)?$", re.I)),
    ("CNBC Indonesia", re.compile(r"^CNBC\s+INDONESIA(?:\s+(?:HD|FHD|SD))?(?:\s+\d+)?$", re.I)),
    ("Kompas TV", re.compile(r"^KOMPAS\s*TV(?:\s+(?:HD|FHD|SD))?(?:\s+\d+)?$", re.I)),
    ("Metro TV", re.compile(r"^METRO\s*TV(?:\s+(?:HD|FHD|SD))?(?:\s+\d+)?$", re.I)),
    ("Nusantara TV", re.compile(r"^NUSANTARA\s*TV(?:\s+(?:HD|FHD|SD))?(?:\s+\d+)?$", re.I)),
    ("Garuda TV", re.compile(r"^GARUDA\s*TV(?:\s+(?:HD|FHD|SD))?(?:\s+\d+)?$", re.I)),
    ("Mentari TV", re.compile(r"^MENTARI\s*TV(?:\s+(?:HD|FHD|SD))?(?:\s+\d+)?$", re.I)),
    ("Sin Po TV", re.compile(r"^SIN\s*PO\s*TV(?:\s+(?:HD|FHD|SD))?(?:\s+\d+)?$", re.I)),
    ("Jak TV", re.compile(r"^JAK\s*TV(?:\s+(?:HD|FHD|SD))?(?:\s+\d+)?$", re.I)),
    ("Moji TV", re.compile(r"^MOJI(?:\s*TV)?(?:\s+(?:HD|FHD|SD))?(?:\s+\d+)?$", re.I)),
    ("tvOne", re.compile(r"^TV\s*ONE(?:\s+(?:HD|FHD|SD))?(?:\s+\d+)?$", re.I)),
    ("Indosiar", re.compile(r"^INDOSIAR(?:\s+(?:HD|FHD|SD))?(?:\s+\d+)?$", re.I)),
    ("SCTV", re.compile(r"^SCTV(?:\s+(?:HD|FHD|SD))?(?:\s+\d+)?$", re.I)),
    ("MNCTV", re.compile(r"^MNC\s*TV(?:\s+(?:HD|FHD|SD))?(?:\s+\d+)?$", re.I)),
    ("GTV", re.compile(r"^GTV(?:\s+(?:HD|FHD|SD))?(?:\s+\d+)?$", re.I)),
    ("iNews", re.compile(r"^I\s*NEWS(?:\s*TV)?(?:\s+(?:HD|FHD|SD))?(?:\s+\d+)?$", re.I)),
    ("RCTI", re.compile(r"^RCTI(?:\s+(?:HD|FHD|SD))?(?:\s+\d+)?$", re.I)),
    ("ANTV", re.compile(r"^ANTV(?:\s+(?:HD|FHD|SD))?(?:\s+\d+)?$", re.I)),
    ("MDTV", re.compile(r"^MDTV(?:\s+(?:HD|FHD|SD))?(?:\s+\d+)?$", re.I)),
    ("RTV", re.compile(r"^RTV(?:\s+(?:HD|FHD|SD))?(?:\s+\d+)?$", re.I)),
)


def compact_space(value: str) -> str:
    return re.sub(r"\s+", " ", value).strip()


def normalized_text(value: str) -> str:
    value = compact_space(value).upper()
    return re.sub(r"[^A-Z0-9]+", " ", value).strip()


def normalized_tvg_id(value: str) -> str:
    value = value.strip().lower()
    value = re.sub(r"(?:\.id)?(?:@?(?:fhd|hd|sd))$", "", value)
    value = re.sub(r"[^a-z0-9]+", "", value)
    return value


def normalized_category(value: str) -> str:
    category = compact_space(value) or "LAINNYA"
    aliases = {
        "INDONESIA": "INDONESIA",
        "BERITA": "BERITA",
        "INTERNASIONAL": "INTERNASIONAL",
        "OLAHRAGA": "SPORTS",
        "FILM": "MOVIES",
        "ANAK": "KIDS",
        "MUSIK": "MUSIC",
        "HIBURAN": "ENTERTAIMENT",
        "DOKUMENTER": "KNOWLEDGE & LIFESTYLE",
    }
    return aliases.get(category.upper(), category.upper())


def known_family(name: str) -> tuple[str, str] | None:
    clean = compact_space(name)
    for display, pattern in KNOWN_CHANNELS:
        if pattern.fullmatch(clean):
            return f"known:{normalized_text(display).lower()}", display
    return None


def source_family(record: dict[str, str]) -> tuple[str, str, bool]:
    known = known_family(record["name"])
    if known:
        return known[0], known[1], True

    tvg_id = normalized_tvg_id(record.get("tvg_id", ""))
    if tvg_id:
        base = re.sub(
            r"(?:\s+(?:HD|FHD|SD))?(?:\s+\d+)?$",
            "",
            compact_space(record["name"]),
            flags=re.I,
        ).strip()
        return f"id:{tvg_id}", base or record["name"], False

    clean_name = normalized_text(record["name"]).lower()
    clean_category = normalized_text(record["category"]).lower()
    return f"name:{clean_category}:{clean_name}", compact_space(record["name"]), False


def parse_request_metadata(metadata: list[str], attrs: dict[str, str]) -> dict[str, str]:
    result = {
        "referrer": attrs.get("http-referrer", "").strip(),
        "origin": "",
        "user_agent": "",
    }
    for raw in metadata:
        line = raw.strip()
        lower = line.lower()
        if lower.startswith("#extvlcopt:http-referrer=") or lower.startswith("#extvlcopt:http-referer="):
            result["referrer"] = line.split("=", 1)[1].strip()
        elif lower.startswith("#extvlcopt:http-origin="):
            result["origin"] = line.split("=", 1)[1].strip()
        elif lower.startswith("#extvlcopt:http-user-agent="):
            result["user_agent"] = line.split("=", 1)[1].strip()
        elif lower.startswith("#kodiprop:inputstream.adaptive.stream_headers="):
            header_text = line.split("=", 1)[1]
            for key, value in parse_qsl(header_text, keep_blank_values=True):
                key_lower = key.lower()
                if key_lower in {"referer", "referrer"}:
                    result["referrer"] = value.strip()
                elif key_lower == "origin":
                    result["origin"] = value.strip()
                elif key_lower == "user-agent":
                    result["user_agent"] = value.strip()
    return result


def split_url_headers(raw_url: str) -> tuple[str, dict[str, str]]:
    raw_url = html.unescape(raw_url.strip())
    match = URL_RE.search(raw_url)
    if not match:
        return "", {}
    value = match.group(0)
    suffix = ""
    if "|" in value:
        value, suffix = value.split("|", 1)
    headers: dict[str, str] = {}
    if suffix:
        for key, header_value in parse_qsl(suffix, keep_blank_values=True):
            headers[key.lower()] = header_value.strip()
    return value.strip(), headers


def parse_m3u(path: Path) -> list[dict[str, str]]:
    entries: list[dict[str, object]] = []
    current: dict[str, object] | None = None

    for raw_line in path.read_text(encoding="utf-8", errors="replace").splitlines():
        line = raw_line.strip()
        if line.startswith("#EXTINF:") or line.startswith("#EXTINF: "):
            if current is not None:
                entries.append(current)
            info, separator, display_name = line.partition(",")
            attrs = {key.lower(): value for key, value in ATTRIBUTE_RE.findall(info)}
            current = {
                "name": compact_space(display_name if separator else attrs.get("tvg-name", "")),
                "attrs": attrs,
                "metadata": [line],
                "urls": [],
            }
        elif current is not None and line:
            if line.startswith("#"):
                current["metadata"].append(line)  # type: ignore[index]
            else:
                url, _ = split_url_headers(line)
                if url:
                    current["urls"].append(line)  # type: ignore[index]

    if current is not None:
        entries.append(current)

    records: list[dict[str, str]] = []
    for entry in entries:
        attrs = entry["attrs"]  # type: ignore[assignment]
        metadata = entry["metadata"]  # type: ignore[assignment]
        name = compact_space(str(entry["name"])) or compact_space(attrs.get("tvg-name", ""))
        if not name:
            name = "Channel tanpa nama"
        category = normalized_category(attrs.get("group-title", ""))
        headers = parse_request_metadata(metadata, attrs)
        urls = entry["urls"]  # type: ignore[assignment]

        if not urls:
            records.append(
                {
                    "name": name,
                    "url": "",
                    "category": category,
                    "referrer": headers["referrer"],
                    "origin": headers["origin"],
                    "user_agent": headers["user_agent"],
                    "logo": attrs.get("tvg-logo", "").strip(),
                    "tvg_id": attrs.get("tvg-id", "").strip(),
                    "source": "playlist",
                }
            )
            continue

        for raw_url in urls:
            url, inline_headers = split_url_headers(raw_url)
            if not url:
                continue
            records.append(
                {
                    "name": name,
                    "url": url,
                    "category": category,
                    "referrer": inline_headers.get("referer", inline_headers.get("referrer", headers["referrer"])),
                    "origin": inline_headers.get("origin", headers["origin"]),
                    "user_agent": inline_headers.get("user-agent", headers["user_agent"]),
                    "logo": attrs.get("tvg-logo", "").strip(),
                    "tvg_id": attrs.get("tvg-id", "").strip(),
                    "source": "playlist",
                }
            )

    return records


def parse_existing_html(path: Path) -> list[dict[str, str]]:
    text = path.read_text(encoding="utf-8", errors="replace")
    match = re.search(r"const\s+CHANNELS\s*=\s*(\[.*?\]);", text, flags=re.S)
    if not match:
        return []
    data = json.loads(match.group(1))
    records = []
    for item in data:
        name = compact_space(str(item.get("n", "")))
        url, inline_headers = split_url_headers(str(item.get("u", "")))
        if not name:
            continue
        records.append(
            {
                "name": name,
                "url": url,
                "category": normalized_category(str(item.get("c", ""))),
                "referrer": inline_headers.get("referer", inline_headers.get("referrer", str(item.get("r", "")).strip())),
                "origin": inline_headers.get("origin", str(item.get("o", "")).strip()),
                "user_agent": inline_headers.get("user-agent", str(item.get("a", "")).strip()),
                "logo": str(item.get("l", "")).strip(),
                "tvg_id": "",
                "source": "bbme-1.30",
            }
        )
    return records


def merge_and_number(records: list[dict[str, str]]) -> list[dict[str, object]]:
    prepared: list[dict[str, object]] = []
    seen: set[tuple[str, str]] = set()

    for record in records:
        if normalized_text(record["name"]) in EXCLUDED_CHANNELS:
            continue
        family, base_name, known = source_family(record)
        url_key = record["url"].strip()
        dedupe_key = (family, url_key or f"missing:{normalized_text(record['name'])}")
        if dedupe_key in seen:
            continue
        seen.add(dedupe_key)
        prepared.append({**record, "family": family, "base_name": base_name, "known": known})

    grouped: dict[str, list[dict[str, object]]] = defaultdict(list)
    for record in prepared:
        grouped[str(record["family"])].append(record)

    # A missing URL is only useful when no playable source for that same channel
    # exists. This keeps every channel name while avoiding dead duplicate cards.
    compacted: list[dict[str, object]] = []
    missing_seen: set[tuple[str, str]] = set()
    for record in prepared:
        family_records = grouped[str(record["family"])]
        has_direct_source = any(bool(item["url"]) for item in family_records)
        if not record["url"] and has_direct_source:
            continue
        if not record["url"]:
            missing_key = (
                normalized_text(str(record["name"])),
                normalized_text(str(record["category"])),
            )
            if missing_key in missing_seen:
                continue
            missing_seen.add(missing_key)
        compacted.append(record)

    grouped = defaultdict(list)
    for record in compacted:
        grouped[str(record["family"])].append(record)

    # Keep all alternative sources for one channel next to each other. Sources
    # merged from BBMe's previous list would otherwise appear at the very end,
    # making labels such as "RCTI 1 dari 4" look incorrect in the UI.
    grouped_order: list[dict[str, object]] = []
    emitted_families: set[str] = set()
    for record in compacted:
        family = str(record["family"])
        if family in emitted_families:
            continue
        emitted_families.add(family)
        grouped_order.extend(grouped[family])
    compacted = grouped_order

    output: list[dict[str, object]] = []
    counters: dict[str, int] = defaultdict(int)
    for record in compacted:
        family = str(record["family"])
        siblings = grouped[family]
        counters[family] += 1
        index = counters[family]
        count = len(siblings)
        original_name = str(record["name"])
        if count > 1 and bool(record["known"]):
            display_name = f"{record['base_name']} {index}"
        elif count > 1:
            display_name = f"{record['base_name']} — Sumber {index}"
        else:
            display_name = original_name

        item: dict[str, object] = {
            "n": display_name,
            "u": record["url"],
            "c": record["category"],
            "g": family,
            "i": index,
            "t": count,
        }
        optional_fields = {
            "r": record["referrer"],
            "o": record["origin"],
            "a": record["user_agent"],
            "l": record["logo"],
        }
        item.update({key: value for key, value in optional_fields.items() if value})
        output.append(item)
    return output


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--m3u", required=True, type=Path)
    parser.add_argument("--existing-html", required=True, type=Path)
    parser.add_argument("--output", required=True, type=Path)
    args = parser.parse_args()

    playlist_records = parse_m3u(args.m3u)
    existing_records = parse_existing_html(args.existing_html)
    channels = merge_and_number(playlist_records + existing_records)
    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text(
        json.dumps(channels, ensure_ascii=False, separators=(",", ":")) + "\n",
        encoding="utf-8",
    )

    playable = sum(1 for channel in channels if channel["u"])
    categories = len({str(channel["c"]) for channel in channels})
    print(
        f"Wrote {len(channels)} channels ({playable} direct sources, "
        f"{len(channels) - playable} listed without a direct URL) across {categories} categories."
    )


if __name__ == "__main__":
    main()
