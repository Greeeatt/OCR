package com.gallery20.ocr;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.googlecode.tesseract.android.TessBaseAPI;

import java.io.File;
import java.io.InputStream;

/**
 * Self-contained OCR screen injected into the Transsion Gallery APK.
 * Receives the current photo URI from PhotoPagerFragment and performs offline
 * Russian + English text recognition using the bundled Tesseract models.
 */
public final class GalleryOcrActivity extends Activity {
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private TextView statusView;
    private TextView resultView;
    private ProgressBar progressView;
    private Uri imageUri;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        imageUri = getIntent() != null ? getIntent().getData() : null;
        if (imageUri == null && getIntent() != null) {
            Object value = getIntent().getParcelableExtra(Intent.EXTRA_STREAM);
            if (value instanceof Uri) imageUri = (Uri) value;
        }

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(18), dp(14), dp(18), dp(18));
        root.setBackgroundColor(0xFF101216);

        TextView title = new TextView(this);
        title.setText("Распознанный текст");
        title.setTextColor(0xFFFFFFFF);
        title.setTextSize(20);
        title.setGravity(Gravity.CENTER_VERTICAL);
        root.addView(title, new LinearLayout.LayoutParams(-1, dp(48)));

        statusView = new TextView(this);
        statusView.setText("Подготовка OCR…");
        statusView.setTextColor(0xFFB8C0CC);
        statusView.setTextSize(13);
        root.addView(statusView, new LinearLayout.LayoutParams(-1, dp(42)));

        progressView = new ProgressBar(this);
        root.addView(progressView, new LinearLayout.LayoutParams(-1, dp(4)));

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        resultView = new TextView(this);
        resultView.setTextColor(0xFFFFFFFF);
        resultView.setTextSize(17);
        resultView.setTextIsSelectable(true);
        resultView.setPadding(dp(4), dp(14), dp(4), dp(14));
        resultView.setText("Здесь появится текст с фотографии.");
        scroll.addView(resultView, new ScrollView.LayoutParams(-1, -2));
        LinearLayout.LayoutParams scrollParams = new LinearLayout.LayoutParams(-1, 0, 1f);
        scrollParams.topMargin = dp(8);
        root.addView(scroll, scrollParams);

        LinearLayout buttons = new LinearLayout(this);
        buttons.setOrientation(LinearLayout.HORIZONTAL);
        Button copy = makeButton("Копировать");
        Button share = makeButton("Поделиться");
        Button close = makeButton("Готово");
        buttons.addView(copy, new LinearLayout.LayoutParams(0, dp(50), 1f));
        buttons.addView(share, new LinearLayout.LayoutParams(0, dp(50), 1f));
        buttons.addView(close, new LinearLayout.LayoutParams(0, dp(50), 1f));
        root.addView(buttons, new LinearLayout.LayoutParams(-1, dp(58)));
        setContentView(root);

        copy.setOnClickListener(v -> copyResult());
        share.setOnClickListener(v -> shareResult());
        close.setOnClickListener(v -> finish());

        if (imageUri == null) {
            progressView.setVisibility(View.GONE);
            statusView.setText("Галерея не передала изображение.");
            resultView.setText("");
            return;
        }
        runOcr();
    }

    private Button makeButton(String label) {
        Button button = new Button(this);
        button.setText(label);
        button.setTextSize(12);
        button.setAllCaps(false);
        return button;
    }

    private int dp(float value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private void runOcr() {
        new Thread(() -> {
            TessBaseAPI api = null;
            Bitmap bitmap = null;
            try {
                bitmap = decodeImage(imageUri, 2200);
                if (bitmap == null) throw new IllegalStateException("Не удалось открыть изображение");

                File root = new File(getFilesDir(), "tesseract");
                File dataDir = new File(root, "tessdata");
                if (!dataDir.exists() && !dataDir.mkdirs()) {
                    throw new IllegalStateException("Не удалось подготовить OCR-модели");
                }
                copyAssetModel("eng.traineddata", new File(dataDir, "eng.traineddata"));
                copyAssetModel("rus.traineddata", new File(dataDir, "rus.traineddata"));

                api = new TessBaseAPI();
                if (!api.init(root.getAbsolutePath(), "rus+eng", TessBaseAPI.OEM_LSTM_ONLY)) {
                    throw new IllegalStateException("Не удалось загрузить модели русского и английского языков");
                }
                api.setPageSegMode(TessBaseAPI.PageSegMode.PSM_AUTO);
                api.setVariable("preserve_interword_spaces", "1");
                api.setImage(bitmap);
                String text = api.getUTF8Text();
                int confidence = api.meanConfidence();
                final String result = text == null ? "" : text.trim();
                final String message = result.isEmpty()
                    ? "Текст на изображении не обнаружен."
                    : "Найден текст · уверенность " + confidence + "%";
                mainHandler.post(() -> {
                    if (isFinishing()) return;
                    progressView.setVisibility(View.GONE);
                    statusView.setText(message);
                    resultView.setText(result);
                });
            } catch (Throwable error) {
                final String message = error.getMessage() == null ? "Ошибка OCR" : error.getMessage();
                mainHandler.post(() -> {
                    if (isFinishing()) return;
                    progressView.setVisibility(View.GONE);
                    statusView.setText("Не удалось распознать изображение: " + message);
                    resultView.setText("");
                });
            } finally {
                if (api != null) api.recycle();
                if (bitmap != null && !bitmap.isRecycled()) bitmap.recycle();
            }
        }, "Gallery-OCR").start();
    }

    private Bitmap decodeImage(Uri uri, int maxDimension) throws Exception {
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        try (InputStream input = getContentResolver().openInputStream(uri)) {
            if (input == null) throw new IllegalStateException("Изображение недоступно");
            BitmapFactory.decodeStream(input, null, bounds);
        }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            throw new IllegalStateException("Неподдерживаемый формат изображения");
        }
        int sample = 1;
        while (bounds.outWidth / sample > maxDimension * 2 ||
               bounds.outHeight / sample > maxDimension * 2) sample *= 2;
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inSampleSize = sample;
        options.inPreferredConfig = Bitmap.Config.ARGB_8888;
        try (InputStream input = getContentResolver().openInputStream(uri)) {
            if (input == null) throw new IllegalStateException("Изображение недоступно");
            Bitmap decoded = BitmapFactory.decodeStream(input, null, options);
            if (decoded == null) return null;
            float scale = Math.min(1f, (float) maxDimension / Math.max(decoded.getWidth(), decoded.getHeight()));
            if (scale >= 1f) return decoded;
            Bitmap scaled = Bitmap.createScaledBitmap(
                decoded,
                Math.max(1, Math.round(decoded.getWidth() * scale)),
                Math.max(1, Math.round(decoded.getHeight() * scale)),
                true
            );
            if (scaled != decoded) decoded.recycle();
            return scaled;
        }
    }

    private void copyAssetModel(String name, File target) throws Exception {
        if (target.isFile() && target.length() > 3_000_000L) return;
        File temporary = new File(target.getParentFile(), name + ".tmp");
        try (InputStream input = getAssets().open("tessdata/" + name);
             java.io.FileOutputStream output = new java.io.FileOutputStream(temporary)) {
            byte[] buffer = new byte[64 * 1024];
            int count;
            while ((count = input.read(buffer)) != -1) output.write(buffer, 0, count);
            output.getFD().sync();
        }
        if (temporary.length() <= 3_000_000L) throw new IllegalStateException("Повреждена модель " + name);
        if (target.exists() && !target.delete()) throw new IllegalStateException("Не удалось обновить модель");
        if (!temporary.renameTo(target)) throw new IllegalStateException("Не удалось установить модель " + name);
    }

    private void copyResult() {
        String text = resultView.getText().toString().trim();
        if (text.isEmpty()) {
            Toast.makeText(this, "Нет текста для копирования", Toast.LENGTH_SHORT).show();
            return;
        }
        ClipboardManager clipboard = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
        clipboard.setPrimaryClip(ClipData.newPlainText("OCR", text));
        Toast.makeText(this, "Текст скопирован", Toast.LENGTH_SHORT).show();
    }

    private void shareResult() {
        String text = resultView.getText().toString().trim();
        if (text.isEmpty()) {
            Toast.makeText(this, "Нет текста для отправки", Toast.LENGTH_SHORT).show();
            return;
        }
        Intent share = new Intent(Intent.ACTION_SEND);
        share.setType("text/plain");
        share.putExtra(Intent.EXTRA_TEXT, text);
        startActivity(Intent.createChooser(share, "Поделиться текстом"));
    }
}
