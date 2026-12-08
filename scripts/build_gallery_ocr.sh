#!/usr/bin/env bash
set -euo pipefail

ROOT="work/gallery-decoded"
APKTOOL="work/apktool.jar"
AAR="$(find "$HOME/.gradle/caches/modules-2/files-2.1/cz.adaptech.tesseract4android/tesseract4android/4.9.0" -type f -name '*.aar' -print -quit)"
test -n "$AAR" && test -s "$AAR"

mkdir -p work/tesseract-aar work/ocr-dex
unzip -q "$AAR" 'classes.jar' 'jni/*' -d work/tesseract-aar
test -s work/tesseract-aar/classes.jar

CLASS_DIR="$(find app/build/intermediates -type d -path '*/javac/debug/compileDebugJavaWithJavac/classes' -print -quit)"
test -n "$CLASS_DIR"
test -s "$CLASS_DIR/com/gallery20/ocr/GalleryOcrActivity.class"

D8="$ANDROID_HOME/build-tools/35.0.0/d8"
"$D8" --min-api 26 \
  --lib "$ANDROID_HOME/platforms/android-35/android.jar" \
  --output work/ocr-dex \
  "$CLASS_DIR/com/gallery20/ocr/GalleryOcrActivity.class" \
  work/tesseract-aar/classes.jar
test -s work/ocr-dex/classes.dex

mkdir -p "$ROOT/assets/tessdata"
cp app/src/main/assets/tessdata/eng.traineddata "$ROOT/assets/tessdata/"
cp app/src/main/assets/tessdata/rus.traineddata "$ROOT/assets/tessdata/"
test -s "$ROOT/assets/tessdata/eng.traineddata"
test -s "$ROOT/assets/tessdata/rus.traineddata"

SO_COUNT=0
while IFS= read -r -d '' SO_FILE; do
  ABI="$(basename "$(dirname "$SO_FILE")")"
  TARGET_DIR="$ROOT/lib/$ABI"
  mkdir -p "$TARGET_DIR"
  TARGET="$TARGET_DIR/$(basename "$SO_FILE")"
  if [[ -f "$TARGET" ]]; then
    if ! cmp -s "$SO_FILE" "$TARGET"; then
      echo "Conflicting native library: $TARGET" >&2
      exit 23
    fi
  else
    cp "$SO_FILE" "$TARGET"
  fi
  SO_COUNT=$((SO_COUNT + 1))
done < <(find work/tesseract-aar/jni -type f -name '*.so' -print0)
test "$SO_COUNT" -gt 0
echo "Tesseract native libraries merged: $SO_COUNT"

java -Xmx4g -jar "$APKTOOL" b -f -o work/gallery-ocr-unsigned.apk "$ROOT"

python3 - <<'PY'
from zipfile import ZipFile, ZIP_DEFLATED
from pathlib import Path

unsigned = Path("work/gallery-ocr-unsigned.apk")
dex = Path("work/ocr-dex/classes.dex")
if not dex.is_file():
    raise SystemExit("OCR DEX was not generated")

with ZipFile(unsigned, "a", ZIP_DEFLATED) as apk:
    names = set(apk.namelist())
    dex_entries = [
        name for name in names
        if name == "classes.dex" or (name.startswith("classes") and name.endswith(".dex"))
    ]
    indexes = [
        1 if name == "classes.dex"
        else int(name[len("classes"):-len(".dex")])
        for name in dex_entries
    ]
    new_entry = "classes" + str(max(indexes, default=0) + 1) + ".dex"
    if new_entry in names:
        raise SystemExit("DEX entry already exists: " + new_entry)
    apk.write(dex, new_entry)

Path("work/ocr-dex-entry.txt").write_text(new_entry + "\n")
print("Added OCR DEX:", new_entry)
PY

BUILD_TOOLS="$ANDROID_HOME/build-tools/35.0.0"
SIGNING_PASSWORD="$(openssl rand -hex 20)"
keytool -genkeypair -noprompt -v \
  -keystore work/gallery-ocr.keystore \
  -storepass "$SIGNING_PASSWORD" -keypass "$SIGNING_PASSWORD" \
  -alias gallery-ocr \
  -dname "CN=Gallery OCR Build" \
  -keyalg RSA -keysize 2048 -validity 10000

"$BUILD_TOOLS/zipalign" -p -f 4 \
  work/gallery-ocr-unsigned.apk work/gallery-ocr-aligned.apk
"$BUILD_TOOLS/apksigner" sign \
  --ks work/gallery-ocr.keystore \
  --ks-pass "pass:$SIGNING_PASSWORD" \
  --key-pass "pass:$SIGNING_PASSWORD" \
  --out work/Transsion-Gallery-OCR.apk \
  work/gallery-ocr-aligned.apk
"$BUILD_TOOLS/apksigner" verify --verbose --print-certs work/Transsion-Gallery-OCR.apk

"$BUILD_TOOLS/aapt" dump badging work/Transsion-Gallery-OCR.apk | tee work/apk-badging.txt
grep -q "package: name='com.gallery20.ocr'" work/apk-badging.txt
"$BUILD_TOOLS/aapt" dump xmltree work/Transsion-Gallery-OCR.apk AndroidManifest.xml > work/manifest-xmltree.txt
python3 - <<'PY'
from pathlib import Path
import re
dump = Path("work/manifest-xmltree.txt").read_text(errors="replace")
authorities = re.findall(r'android:authorities[^=]*="([^"]+)"', dump)
if not authorities:
    raise SystemExit("No provider authorities found in rebuilt APK manifest")
conflicts = [
    value for group in authorities for value in group.split(";")
    if value.startswith("com.gallery20.") and not value.startswith("com.gallery20.ocr.")
]
if conflicts:
    raise SystemExit("Provider authority conflict with stock Gallery: " + ", ".join(conflicts))
if not any("firebaseinitprovider" in value for value in authorities):
    print("NOTICE: no explicit firebaseinitprovider entry in final manifest")
print("Verified provider authorities:", authorities)
PY
grep -q 'menu_ocr' "$ROOT/res/menu/album_photo_top_menu.xml"
grep -q 'GalleryOcrActivity' "$ROOT/AndroidManifest.xml"
unzip -l work/Transsion-Gallery-OCR.apk | grep -E 'classes[0-9]*\.dex|assets/tessdata/(eng|rus)\.traineddata|lib/.+\.so'
sha256sum work/Transsion-Gallery-OCR.apk
du -h work/Transsion-Gallery-OCR.apk
