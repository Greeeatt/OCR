#!/usr/bin/env python3
"""Read-only report of safe OCR integration points in a decoded Transsion Gallery APK."""
from pathlib import Path
import re
import sys
import xml.etree.ElementTree as ET

root = Path(sys.argv[1])
if not root.is_dir():
    raise SystemExit(f"Decoded APK folder not found: {root}")

def heading(value):
    print("\n" + "=" * 18 + f" {value} " + "=" * 18)

def print_file(path, max_lines=260):
    if not path.exists():
        print(f"[missing] {path}")
        return
    lines = path.read_text(errors="replace").splitlines()
    for i, line in enumerate(lines[:max_lines], 1):
        print(f"{i:04d}: {line}")
    if len(lines) > max_lines:
        print(f"... truncated: {len(lines) - max_lines} more lines")

def smali_classes(rel):
    return sorted(root.glob("smali*/" + rel))

# Resolve resource IDs so callbacks can be tied to the exact stock menu items.
public_xml = root / "res/values/public.xml"
resource_ids = {}
if public_xml.exists():
    try:
        tree = ET.parse(public_xml)
        for node in tree.getroot().findall("public"):
            rid = node.get("id")
            typ = node.get("type")
            name = node.get("name")
            if rid and typ and name:
                resource_ids[(typ, name)] = rid.lower()
    except ET.ParseError as exc:
        print("Cannot parse public.xml:", exc)

for typ in ("menu", "id", "string"):
    heading("Resource IDs: " + typ)
    for (resource_type, name), rid in sorted(resource_ids.items()):
        if resource_type == typ and (typ == "menu" or re.search(r"(?i)(menu|photo|pager|ocr)", name)):
            print(f"{rid} {typ}/{name}")

for label, rel in [
    ("PhotoPagerActivity", "com/gallery20/activities/PhotoPagerActivity.smali"),
    ("PhotoPagerFragment", "com/gallery20/activities/fragment/PhotoPagerFragment.smali"),
]:
    paths = smali_classes(rel)
    heading(label + " class and integration methods")
    if not paths:
        print("[not found]")
        continue
    for p in paths:
        print("SOURCE:", p)
        lines = p.read_text(errors="replace").splitlines()
        for i, line in enumerate(lines):
            if line.startswith(".class") or line.startswith(".super") or line.startswith(".field"):
                print(f"{i+1:04d}: {line}")
        print("\n--- all method signatures ---")
        for i, line in enumerate(lines):
            if line.startswith(".method"):
                print(f"{i+1:04d}: {line}")
        print("\n--- callbacks and lifecycle methods ---")
        interesting = re.compile(
            r"^\.method .* (onCreateOptionsMenu|onOptionsItemSelected|onCreate|onActivityResult|"
            r"onMenuItemClick|onClick|onCreateContextMenu|onPrepareOptionsMenu|"
            r"onMenuItemSelected|onContextItemSelected)\\("
        )
        i = 0
        while i < len(lines):
            if interesting.search(lines[i]):
                j = i + 1
                while j < len(lines) and not lines[j].startswith(".end method"):
                    j += 1
                block = lines[i:min(j+1, len(lines))]
                print("\n".join(f"{i+k+1:04d}: {line}" for k, line in enumerate(block[:320])))
                if len(block) > 320:
                    print("... method truncated ...")
                i = j
            i += 1

heading("Stock menus")
menu_dir = root / "res/menu"
if menu_dir.exists():
    for path in sorted(menu_dir.glob("*.xml")):
        text = path.read_text(errors="replace")
        if "menu_photo_info" in text or "album_photo" in path.name or "pager" in path.name:
            print("\nFILE:", path.relative_to(root))
            print_file(path, 120)

# Locate exact resource IDs and listener code throughout all dex/smali folders.
targets = {
    rid for (typ, name), rid in resource_ids.items()
    if typ == "id" and re.search(r"(?i)(menu_photo_info|menu_add_to_album|menu_play_slide|menu_setting_wallpaper)", name)
}
needle_patterns = [
    re.compile(r"setOnMenuItemClickListener|onMenuItemClick|onOptionsItemSelected|onMenuItemSelected"),
    re.compile(r"getItemId\\(\\)|getItemId"),
]
heading("Menu event wiring and exact photo-info item references")
files = sorted(root.glob("smali*/**/*.smali"))
hits = 0
for path in files:
    lines = path.read_text(errors="replace").splitlines()
    matching = []
    for i, line in enumerate(lines):
        if any(p.search(line) for p in needle_patterns) or any(rid in line.lower() for rid in targets):
            matching.append(i)
    if not matching:
        continue
    # Print the containing method, deduplicated.
    printed = set()
    for idx in matching:
        start = idx
        while start >= 0 and not lines[start].startswith(".method"):
            start -= 1
        end = idx
        while end < len(lines) and not lines[end].startswith(".end method"):
            end += 1
        if start < 0 or end >= len(lines) or start in printed:
            continue
        printed.add(start)
        hits += 1
        print("\nSOURCE:", path.relative_to(root), f"(line {idx+1})")
        block = lines[start:min(end+1, start+260)]
        print("\n".join(f"{start+k+1:04d}: {line}" for k, line in enumerate(block)))
        if end - start + 1 > 260:
            print("... method truncated ...")
        if hits >= 24:
            print("\n[callback report capped at 24 methods]")
            break
    if hits >= 24:
        break

heading("Manifest")
print_file(root / "AndroidManifest.xml", 260)

heading("Architecture")
for p in sorted((root / "lib").glob("*/*")):
    if p.is_file():
        print(p.relative_to(root))
