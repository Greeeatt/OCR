#!/usr/bin/env python3
"""Read-only report of safe OCR integration points in a decoded Transsion Gallery APK."""
from pathlib import Path
import re
import sys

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
        print("\n--- methods ---")
        interesting = re.compile(
            r"^\.method .* (onCreateOptionsMenu|onOptionsItemSelected|onCreate|onActivityResult|"
            r"onMenuItemClick|onClick|onCreateContextMenu|onPrepareOptionsMenu)\("
        )
        i = 0
        while i < len(lines):
            if interesting.search(lines[i]):
                j = i + 1
                while j < len(lines) and not lines[j].startswith(".end method"):
                    j += 1
                block = lines[i:min(j+1, len(lines))]
                print("\n".join(f"{i+k+1:04d}: {line}" for k, line in enumerate(block[:260])))
                if len(block) > 260:
                    print("... method truncated ...")
                i = j
            i += 1
        print("\n--- selected constant strings ---")
        for i, line in enumerate(lines):
            if "const-string" in line and re.search(r"(?i)(uri|path|photo|image|menu|toolbar|pager|share|content)", line):
                print(f"{i+1:04d}: {line}")

for rel in [
    "res/menu/album_photo_bottom_menu.xml",
    "res/menu/album_photo_top_menu.xml",
    "res/values/public.xml",
    "AndroidManifest.xml",
]:
    heading(rel)
    print_file(root / rel, 240)

heading("Architecture")
for p in sorted((root / "lib").glob("*/*")):
    if p.is_file():
        print(p.relative_to(root))
