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
