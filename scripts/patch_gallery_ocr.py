#!/usr/bin/env python3
"""Patch the Transsion Gallery viewer to launch an embedded offline OCR activity."""
from pathlib import Path
import re
import sys

if len(sys.argv) != 2:
    raise SystemExit("usage: patch_gallery_ocr.py <apktool-decoded-dir>")

root = Path(sys.argv[1])
manifest = root / "AndroidManifest.xml"
top_menu = root / "res/menu/album_photo_top_menu.xml"
public_xml = root / "res/values/public.xml"
strings_xml = root / "res/values/strings.xml"
fragment = root / "smali/com/gallery20/activities/fragment/PhotoPagerFragment.smali"

for p in (manifest, top_menu, public_xml, strings_xml, fragment):
    if not p.is_file():
        raise SystemExit(f"required Gallery file is missing: {p.relative_to(root)}")

manifest_text = manifest.read_text(encoding="utf-8")
if 'package="com.gallery20"' not in manifest_text:
    raise SystemExit("unexpected base application package; refusing to patch")
if "GalleryOcrActivity" in manifest_text:
    raise SystemExit("GalleryOcrActivity is already registered")

# Preserve the stock Gallery installation as a separate application.
manifest_text = manifest_text.replace('package="com.gallery20"', 'package="com.gallery20.ocr"', 1)

# Isolate EVERY provider authority, including FirebaseInitProvider, so the
# stock package can remain installed. Authorities are package-scoped strings;
# component class names and the internal com.gallery20 Java namespace stay intact.
authority_map = {}
authority_pattern = re.compile(r'(android:authorities=")([^"]+)(")')
def rewrite_authorities(match):
    rewritten = []
    for authority in match.group(2).split(";"):
        original = authority.strip()
        updated = original
        if original.startswith("com.gallery20.") and not original.startswith("com.gallery20.ocr."):
            updated = "com.gallery20.ocr." + original[len("com.gallery20."):]
            authority_map[original] = updated
        rewritten.append(updated)
    return match.group(1) + ";".join(rewritten) + match.group(3)

manifest_text = authority_pattern.sub(rewrite_authorities, manifest_text)
for original, updated in authority_map.items():
    print(f"provider_authority: {original} -> {updated}")

# Refuse to produce a clone while any provider still claims the stock namespace.
for authority_group in authority_pattern.findall(manifest_text):
    for authority in authority_group[1].split(";"):
        if authority.strip().startswith("com.gallery20.") and not authority.strip().startswith("com.gallery20.ocr."):
            raise SystemExit("provider authority still conflicts with stock Gallery: " + authority)

# A shared UID cannot be reused by an app signed with a different certificate.
manifest_text = re.sub(r'\s+android:sharedUserId="[^"]+"', "", manifest_text)
manifest_text = re.sub(r'\s+android:sharedUserMaxSdkVersion="[^"]+"', "", manifest_text)

activity = (
    '    <activity android:name="com.gallery20.ocr.GalleryOcrActivity" '
    'android:exported="false" android:label="@string/str_ocr" '
    'android:theme="@android:style/Theme.Material.Light.NoActionBar" />\n'
)
if "</application>" not in manifest_text:
    raise SystemExit("AndroidManifest.xml has no application closing tag")
manifest_text = manifest_text.replace("</application>", activity + "</application>", 1)
manifest.write_text(manifest_text, encoding="utf-8")

# Reuse the next free resource ID in the existing application package.
public_text = public_xml.read_text(encoding="utf-8")
public_entries = re.findall(
    r'<public\s+type="id"\s+name="([^"]+)"\s+id="(0x[0-9a-fA-F]+)"',
    public_text,
)
existing = {name: int(resource_id, 16) for name, resource_id in public_entries}
if "menu_ocr" in existing:
    resource_id = existing["menu_ocr"]
else:
    resource_id = max(existing.values(), default=0x7F080000) + 1
    if resource_id > 0x7F08FFFF:
        raise SystemExit("no free Gallery ID resource slot remains")
    line = f'    <public type="id" name="menu_ocr" id="0x{resource_id:08x}" />\n'
    if "</resources>" not in public_text:
        raise SystemExit("public.xml has no resources closing tag")
    public_text = public_text.replace("</resources>", line + "</resources>", 1)
    public_xml.write_text(public_text, encoding="utf-8")

ids_xml = root / "res/values/ids.xml"
if ids_xml.exists():
    ids_text = ids_xml.read_text(encoding="utf-8")
    if 'name="menu_ocr"' not in ids_text:
        ids_text = ids_text.replace("</resources>", '    <item type="id" name="menu_ocr" />\n</resources>', 1)
else:
    ids_text = '<?xml version="1.0" encoding="utf-8"?>\n<resources>\n    <item type="id" name="menu_ocr" />\n</resources>\n'
ids_xml.write_text(ids_text, encoding="utf-8")

menu_text = top_menu.read_text(encoding="utf-8")
if "menu_ocr" not in menu_text:
    menu_item = (
        '    <item android:id="@id/menu_ocr" android:title="@string/str_ocr" '
        'app:showAsAction="never" />\n'
    )
    menu_text = menu_text.replace("</menu>", menu_item + "</menu>", 1)
top_menu.write_text(menu_text, encoding="utf-8")

strings_text = strings_xml.read_text(encoding="utf-8")
if 'name="str_ocr"' not in strings_text:
    strings_text = strings_text.replace(
        "</resources>",
        '    <string name="str_ocr">Распознать текст</string>\n</resources>',
        1,
    )
strings_xml.write_text(strings_text, encoding="utf-8")

# Update any literal copies of provider authority strings too.
for pattern in ("smali*/**/*.smali", "res/**/*.xml"):
    for path in root.glob(pattern):
        text = path.read_text(encoding="utf-8", errors="replace")
        updated = text
        for old, new in authority_map.items():
            updated = updated.replace(old, new)
        if updated != text:
            path.write_text(updated, encoding="utf-8")

# Hook the toolbar overflow action to the currently displayed item, not the
# initial fragment argument. PhotoPagerFragment.L() returns the active media
# item and a0.O() returns that item's content Uri.
fragment_text = fragment.read_text(encoding="utf-8")
if ".super Lcom/gallery20/activities/fragment/AbsFragment;" not in fragment_text:
    raise SystemExit("PhotoPagerFragment superclass mismatch")
if ".method private L()Lcom/gallery20/h/a0;" not in fragment_text:
    raise SystemExit("current-photo accessor L() not found")
item_class = root / "smali/com/gallery20/h/a0.smali"
if not item_class.is_file() or ".method public O()Landroid/net/Uri;" not in item_class.read_text(encoding="utf-8"):
    raise SystemExit("current-photo Uri accessor a0.O() not found")
if "onOptionsItemSelected(Landroid/view/MenuItem;)Z" in fragment_text:
    raise SystemExit("PhotoPagerFragment already overrides onOptionsItemSelected")

hook = f"""
.method public onOptionsItemSelected(Landroid/view/MenuItem;)Z
    .locals 5

    invoke-interface {{p1}}, Landroid/view/MenuItem;->getItemId()I
    move-result v0

    const v1, 0x{resource_id:08x}
    if-ne v0, v1, :cond_gallery_ocr_delegate

    invoke-direct {{p0}}, Lcom/gallery20/activities/fragment/PhotoPagerFragment;->L()Lcom/gallery20/h/a0;
    move-result-object v0
    if-eqz v0, :cond_gallery_ocr_no_uri

    invoke-virtual {{v0}}, Lcom/gallery20/h/a0;->O()Landroid/net/Uri;
    move-result-object v2
    if-eqz v2, :cond_gallery_ocr_no_uri

    new-instance v0, Landroid/content/Intent;
    invoke-virtual {{p0}}, Landroidx/fragment/app/Fragment;->getContext()Landroid/content/Context;
    move-result-object v1
    const-class v3, Lcom/gallery20/ocr/GalleryOcrActivity;
    invoke-direct {{v0, v1, v3}}, Landroid/content/Intent;-><init>(Landroid/content/Context;Ljava/lang/Class;)V

    const-string v1, "image/*"
    invoke-virtual {{v0, v2, v1}}, Landroid/content/Intent;->setDataAndType(Landroid/net/Uri;Ljava/lang/String;)Landroid/content/Intent;

    const/4 v1, 0x1
    invoke-virtual {{v0, v1}}, Landroid/content/Intent;->addFlags(I)Landroid/content/Intent;

    invoke-virtual {{p0, v0}}, Landroidx/fragment/app/Fragment;->startActivity(Landroid/content/Intent;)V
    const/4 v0, 0x1
    return v0

    :cond_gallery_ocr_no_uri
    const/4 v0, 0x1
    return v0

    :cond_gallery_ocr_delegate
    invoke-super {{p0, p1}}, Lcom/gallery20/activities/fragment/AbsFragment;->onOptionsItemSelected(Landroid/view/MenuItem;)Z
    move-result v0
    return v0
.end method
"""
fragment.write_text(fragment_text.rstrip() + "\n" + hook, encoding="utf-8")

# Summarise the exact changes so CI logs capture the patched identity and ID.
print("PATCH_OK")
print("applicationId=com.gallery20.ocr")
print(f"menu_ocr_id=0x{resource_id:08x}")
print("current_photo_source=PhotoPagerFragment.L()->a0.O()")
print("activity=com.gallery20.ocr.GalleryOcrActivity")
