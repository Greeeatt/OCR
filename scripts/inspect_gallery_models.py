#!/usr/bin/env python3
from pathlib import Path
import re, sys

root = Path(sys.argv[1])
targets = [
    "com/gallery20/h/a0.smali",
    "com/gallery20/activities/g/i.smali",
    "com/gallery20/activities/model/PhotoUIModel.smali",
]
for relative in targets:
    matches = list(root.glob("smali*/" + relative))
    for path in matches:
        print("\n### CLASS " + relative)
        for i, line in enumerate(path.read_text(errors="replace").splitlines(), 1):
            if line.startswith((".class", ".super", ".implements", ".field", ".method")):
                print(f"{i:04d}: {line}")

# Locate current-item model URI accessor candidates and the viewer's click/menu methods.
needles = re.compile(r"(media_photo_uri|contentUri|photoUri|getUri|uri\(\)|get.*Uri|setOnClickListener|onOptionsItemSelected|onCreateOptionsMenu)", re.I)
for path in sorted(root.glob("smali*/com/gallery20/**/*.smali")):
    lines = path.read_text(errors="replace").splitlines()
    if "PhotoPagerFragment.smali" in path.name or path.name in ("a0.smali", "i.smali"):
        for i, line in enumerate(lines):
            if needles.search(line):
                print(f"{path.relative_to(root)}:{i+1}: {line.strip()}")

# Manifest identity and resource-ID allocation data needed by the patcher.
manifest = root / "AndroidManifest.xml"
if manifest.exists():
    import xml.etree.ElementTree as ET
    tree = ET.parse(manifest)
    mroot = tree.getroot()
    ns = "{http://schemas.android.com/apk/res/android}"
    print("\\n### MANIFEST")
    print("package =", mroot.attrib.get("package"))
    for element in mroot.iter():
        name = element.attrib.get(ns + "name")
        authority = element.attrib.get(ns + "authorities")
        if name or authority:
            print(element.tag, "name =", name, "authorities =", authority)

public_xml = root / "res/values/public.xml"
if public_xml.exists():
    pub = ET.parse(public_xml).getroot()
    ids = []
    for item in pub.findall("public"):
        if item.attrib.get("type") == "id":
            try: ids.append((int(item.attrib["id"], 16), item.attrib.get("name")))
            except (KeyError, ValueError): pass
    print("\\n### RESOURCE ID ALLOCATION")
    print("max id =", max(ids) if ids else None)
    print("count id resources =", len(ids))

top_menu = root / "res/menu/album_photo_top_menu.xml"
if top_menu.exists():
    print("\\n### TOP MENU")
    print(top_menu.read_text(errors="replace"))

fragment = root / "smali/com/gallery20/activities/fragment/PhotoPagerFragment.smali"
if fragment.exists():
    methods = [line for line in fragment.read_text(errors="replace").splitlines()
               if line.startswith(".method") and "onOptionsItemSelected" in line]
    print("\\n### EXISTING MENU OVERRIDES", methods)
