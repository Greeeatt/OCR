#!/usr/bin/env python3
from pathlib import Path
import re
import sys

root = Path(sys.argv[1])
smali_files = sorted(root.glob("smali*/**/*.smali"))

def print_method(path, name):
    lines = path.read_text(errors="replace").splitlines()
    for i, line in enumerate(lines):
        if line.startswith(".method") and name in line:
            j = i + 1
            while j < len(lines) and not lines[j].startswith(".end method"):
                j += 1
            print(f"\n### {path.relative_to(root)} :: {line}")
            for k in range(i, min(j + 1, i + 650)):
                print(f"{k+1:04d}: {lines[k]}")
            if j - i + 1 > 650:
                print("... truncated")
            return

# PhotoPagerFragment: identify current-item and handler-registration APIs.
fragment = root / "smali/com/gallery20/activities/fragment/PhotoPagerFragment.smali"
for method in (" y(Landroid/util/ArrayMap;)V", " S()Lcom/gallery20/activities/model/PhotoUIModel;", " J(I)Landroid/content/Intent;", " L()Lcom/gallery20/h/a0;"):
    print_method(fragment, method)

# Shared base class handler infrastructure.
base = root / "smali/com/gallery20/activities/fragment/AbsFragment.smali"
for method in (" y(Landroid/util/ArrayMap;)V", " onOptionsItemSelected(Landroid/view/MenuItem;)Z", " A(I)Z"):
    print_method(base, method)

# Print PhotoUIModel class details and all methods.
for path in smali_files:
    lines = path.read_text(errors="replace").splitlines()
    if any("Lcom/gallery20/activities/model/PhotoUIModel;" in line and line.startswith(".class") for line in lines):
        print(f"\n### MODEL {path.relative_to(root)}")
        for i, line in enumerate(lines):
            if line.startswith(".class") or line.startswith(".super") or line.startswith(".field") or line.startswith(".method"):
                print(f"{i+1:04d}: {line}")
        for method in (" getUri", " getPath", "getContentUri", " getContentUri", " getMediaUri", " getFilePath"):
            print_method(path, method)

# Find exact bottom-menu resource references and PhotoUIModel references in gallery smali.
for path in smali_files:
    if "/com/gallery20/" not in str(path):
        continue
    lines = path.read_text(errors="replace").splitlines()
    hits = [i for i, line in enumerate(lines) if any(x in line.lower() for x in ("0x7f0c0001", "0x7f0801b1", "photo_uimodel"))]
    for hit in hits:
        start = hit
        while start >= 0 and not lines[start].startswith(".method"):
            start -= 1
        end = hit
        while end < len(lines) and not lines[end].startswith(".end method"):
            end += 1
        print(f"\n### REFERENCE {path.relative_to(root)} line {hit+1}")
        for i in range(max(start,0), min(end+1, start+350)):
            print(f"{i+1:04d}: {lines[i]}")

# Bottom menu might be a custom layout instead of a native menu.
for folder in ("res/layout", "res/layout-land", "res/layout-sw600dp", "res/menu"):
    directory = root / folder
    if not directory.exists():
        continue
    for path in sorted(directory.glob("*.xml")):
        text = path.read_text(errors="replace")
        if any(s in text.lower() for s in ("bottommenu", "overlay_bottommenu", "menu_photo_info", "album_photo_bottom_menu")):
            print(f"\n### RESOURCE {path.relative_to(root)}")
            print(text[:22000])
