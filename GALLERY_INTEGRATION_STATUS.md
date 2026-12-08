# Transsion AI Gallery + LensText integration

Target APK: AI Gallery 4.4.0.089 (versionCode 40400089), package `com.gallery20`.

The uploaded APK was inspected locally and its SHA-256 was confirmed as:

`388f189d2cf15b7582f628f7f09a830e0bee803d7c896eaae1a58fb38bc6a6ac`

This matches the published checksum for the exact APKMirror release. The package targets API 33, supports API 26+, and contains ARMv7 native libraries.

Candidate integration surface found in the manifest and resources:
- Photo viewer: `com.gallery20.activities.PhotoPagerActivity`
- Viewer fragment: `com.gallery20.activities.fragment.PhotoPagerFragment`
- Existing photo-viewer menu resources: `album_photo_top_menu.xml` and `album_photo_bottom_menu.xml`

The integration goal is to preserve the original gallery screens and add LensText's offline Russian/English OCR to the photo viewer. The original package will remain installed; the modified copy will use a distinct application ID and its own signing key.

No emulator, instrumented test, or automated OCR test is part of this branch. The current workflow only downloads, checksum-verifies, and statically decodes the base APK to inspect the exact menu and viewer event handlers before making a patch.
