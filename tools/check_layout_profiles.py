#!/usr/bin/env python3
"""Static checks that Android's own build does not make.

- every page and the ids shared between pages are still in the layouts;
- text columns keep a usable width on compact phones;
- English and Vietnamese have the same strings with the same placeholders.
"""
from pathlib import Path
import re
import xml.etree.ElementTree as ET

RES = Path(__file__).resolve().parents[1] / "app/src/main/res"
JAVA = RES.parent / "java/com/havaem/guard"
ANDROID = "{http://schemas.android.com/apk/res/android}"


def read_dp(path: Path):
    return {
        item.attrib["name"]: float(item.text[:-2])
        for item in ET.parse(path).getroot().findall("dimen")
        if (item.text or "").endswith("dp")
    }


base = read_dp(RES / "values/dimens.xml")
large = {**base, **read_dp(RES / "values-w420dp/dimens.xml")}
CARD_PADDING = 18
SWITCH_COLUMN = 68

profiles = [320, 360, 393, 411, 430, 480]
for width in profiles:
    d = large if width >= 420 else base
    text = width - 2 * d["page_horizontal_padding"] - 2 * CARD_PADDING - SWITCH_COLUMN
    assert text >= 180, f"{width}dp: text beside a switch is too narrow ({text}dp)"
assert base["top_bar_height"] >= 48, "top bar is too small for the back button"

ids = {
    node.attrib[ANDROID + "id"].split("/")[1]
    for layout in (RES / "layout").glob("*.xml")
    for node in ET.parse(layout).getroot().iter()
    if ANDROID + "id" in node.attrib
}
used = {
    name
    for source in JAVA.glob("*.java")
    for name in re.findall(r"(?<!android\.)R\.id\.(\w+)", source.read_text(encoding="utf-8"))
}
assert used <= ids, f"ids used in code but missing from the layouts: {sorted(used - ids)}"


def strings(folder: str):
    return {
        item.attrib["name"]: sorted(re.findall(r"%\d\$\w", "".join(item.itertext())))
        for path in (RES / folder).glob("*strings.xml")
        for item in ET.parse(path).getroot().findall("string")
    }


english, vietnamese = strings("values"), strings("values-vi")
different = {k for k in english.keys() | vietnamese.keys() if english.get(k) != vietnamese.get(k)}
assert not different, f"English and Vietnamese strings differ: {sorted(different)}"

print(f"Layout checks passed: {len(profiles)} widths, {len(used)} ids, {len(english)} strings per language")
