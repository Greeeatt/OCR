#!/usr/bin/env python3
from pathlib import Path
import sys
import xml.etree.ElementTree as ET

root = Path(sys.argv[1])
pub = root / "res/values/public.xml"
targets = {}
if pub.exists():
    for item in ET.parse(pub).getroot().findall("public"):
        typ, name, rid = item.get("type"), item.get("name"), item.get("id")
        if typ == "menu" or (typ == "id" and name and name.startswith("menu_")):
            print("RESOURCE", typ, name, rid)
        if typ == "id" and name in {
            "menu_photo_info", "menu_add_to_album", "menu_play_slide", "menu_setting_wallpaper"
        } and rid:
            targets[name] = rid.lower()

for p in sorted((root / "res/menu").glob("*.xml")):
    txt = p.read_text(errors="replace")
    if "album_photo" in p.name or any(name in txt for name in targets):
        print("\nMENU", p)
        print(txt[:12000])

menu_resources = {}
for (typ, name), rid in []:
    pass
for item in ET.parse(pub).getroot().findall("public") if pub.exists() else []:
    if item.get("type") == "menu" and item.get("name") == "album_photo_bottom_menu":
        menu_resources[item.get("name")] = item.get("id", "").lower()

needles = [
    "onMenuItemClick", "setOnMenuItemClickListener", "onOptionsItemSelected",
    "onMenuItemSelected", "menu_photo_info", "Lcom/gallery20/activities/fragment/AbsFragment;->i:",
    "Landroid/util/ArrayMap;->put", "0x7f0c0001"
]
for name, rid in targets.items():
    needles.append(rid)
for rid in menu_resources.values():
    needles.append(rid)

count = 0
for p in sorted(root.glob("smali*/**/*.smali")):
    if "/com/gallery20/" not in str(p) and "/com/transsion/" not in str(p):
        continue
    lines = p.read_text(errors="replace").splitlines()
    hits = [i for i, line in enumerate(lines) if any(n in line for n in needles)]
    if not hits:
        continue
    seen = set()
    for hit in hits:
        a = hit
        while a >= 0 and not lines[a].startswith(".method"):
            a -= 1
        b = hit
        while b < len(lines) and not lines[b].startswith(".end method"):
            b += 1
        if a < 0 or b >= len(lines) or a in seen:
            continue
        seen.add(a)
        print("\nSMALI", p.relative_to(root), "METHOD", lines[a], "HIT", hit + 1)
        for i in range(a, min(b + 1, a + 260)):
            print(f"{i+1:04d}: {lines[i]}")
        if b - a + 1 > 260:
            print("... method truncated ...")
        count += 1
        if count >= 30:
            print("Callback scan capped at 30 methods")
            raise SystemExit(0)

print("\nMANIFEST")
manifest = root / "AndroidManifest.xml"
if manifest.exists():
    print(manifest.read_text(errors="replace")[:20000])
