# Third-party notices

LensText has no advertising SDK, analytics SDK, cloud OCR client, or runtime network client.

## OCR engine

- Tesseract4Android 4.9.0 (Android Java/JNI wrapper): Apache License 2.0.
- Tesseract OCR 5.5.1: Apache License 2.0.
- Leptonica and bundled image codecs retain their upstream licensing and notices.

Tesseract4Android source and usage: https://github.com/adaptech-cz/Tesseract4Android

## OCR language models

- eng.traineddata and rus.traineddata from tesseract-ocr/tessdata_fast.
- Repository revision pinned in app/build.gradle.kts: 87416418657359cb625c412a48b6e1d6d41c29bd.
- tessdata_fast is distributed under Apache License 2.0.
- Models are downloaded during build and packaged in APK assets. The installed app does not download them.

Source and license: https://github.com/tesseract-ocr/tessdata_fast

## Android libraries

AndroidX Activity, AppCompat, Core, ExifInterface, CameraX and Material Components use their respective upstream Apache License 2.0 terms.

LensText opens only the image explicitly chosen by the user or captured by its camera screen. OCR runs locally in the application process.
