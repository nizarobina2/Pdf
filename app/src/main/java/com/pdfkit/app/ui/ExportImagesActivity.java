package com.pdfkit.app.ui;

import android.content.ContentValues;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.widget.RadioGroup;
import android.widget.TextView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;

import com.google.android.material.button.MaterialButton;
import com.pdfkit.app.PdfKitApp;
import com.pdfkit.app.R;
import com.pdfkit.app.data.PdfLibrary;
import com.pdfkit.app.pdf.PdfOps;
import com.pdfkit.app.util.Prefs;
import com.pdfkit.app.util.Ui;

import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class ExportImagesActivity extends BaseActivity {

    private Uri uri;
    private int pageCount;
    private ActivityResultLauncher<String[]> picker;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_export_images);

        com.google.android.material.appbar.MaterialToolbar toolbar = findViewById(R.id.toolbar);
        setupToolbar(toolbar);
        ((TextView) findViewById(R.id.title)).setText(R.string.export_images);

        picker = registerForActivityResult(new ActivityResultContracts.OpenMultipleDocuments(), uris -> {
            if (uris != null && !uris.isEmpty()) setFile(uris.get(0));
        });
        findViewById(R.id.pick).setOnClickListener(v -> picker.launch(new String[]{"application/pdf"}));
        findViewById(R.id.export_btn).setOnClickListener(v -> export());

        uri = getIntent().getData();
        if (uri != null) {
            setFile(uri);
        } else {
            picker.launch(new String[]{"application/pdf"});
        }
    }

    private void setFile(Uri u) {
        uri = u;
        ((TextView) findViewById(R.id.file_name)).setText(PdfLibrary.queryName(this, u));
        showProgress(getString(R.string.processing));
        PdfKitApp.io().execute(() -> {
            try {
                pageCount = PdfOps.pageCount(this, u);
                runOnUiThread(() -> {
                    hideProgress();
                    ((TextView) findViewById(R.id.page_info)).setText(getString(R.string.pages, pageCount));
                });
            } catch (Exception e) {
                runOnUiThread(() -> {
                    hideProgress();
                    Ui.toast(this, getString(R.string.open_file_failed));
                });
            }
        });
    }

    private void export() {
        if (uri == null || pageCount == 0) return;
        int dpi = 150;
        int id = ((RadioGroup) findViewById(R.id.dpi_group)).getCheckedRadioButtonId();
        if (id == R.id.dpi_96) dpi = 96;
        else if (id == R.id.dpi_220) dpi = 220;

        if (!Prefs.isPro(this) && pageCount > 10) {
            Ui.toast(this, getString(R.string.pro_batch_limit));
            startActivity(new android.content.Intent(this, ProActivity.class));
            return;
        }

        final int fDpi = dpi;
        final String stamp = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date());
        showProgress(getString(R.string.rendering));
        PdfKitApp.io().execute(() -> {
            int saved = 0;
            try {
                for (int i = 0; i < pageCount; i++) {
                    Bitmap bmp = PdfOps.renderPage(this, uri, i, Math.round(8.5f * 72 * (fDpi / 96f)) * 2);
                    if (bmp == null) continue;
                    saveImage(bmp, getString(R.string.exported_image_name, stamp, i + 1));
                    saved++;
                    bmp.recycle();
                }
                final int count = saved;
                runOnUiThread(() -> {
                    hideProgress();
                    Ui.confirm(this, getString(R.string.done_message),
                            getString(R.string.pages, count), () -> finish());
                });
            } catch (Exception e) {
                runOnUiThread(() -> {
                    hideProgress();
                    Ui.error(this, e);
                });
            }
        });
    }

    private void saveImage(Bitmap bmp, String displayName) throws Exception {
        ContentValues cv = new ContentValues();
        cv.put(MediaStore.MediaColumns.DISPLAY_NAME, displayName);
        cv.put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg");
        if (android.os.Build.VERSION.SDK_INT >= 29) {
            cv.put(MediaStore.MediaColumns.RELATIVE_PATH,
                    Environment.DIRECTORY_PICTURES + "/PDF Kit");
            cv.put(MediaStore.MediaColumns.IS_PENDING, 1);
            Uri out = getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, cv);
            if (out == null) throw new Exception("insert failed");
            try (OutputStream os = getContentResolver().openOutputStream(out)) {
                bmp.compress(Bitmap.CompressFormat.JPEG, 90, os);
            }
            ContentValues done = new ContentValues();
            done.put(MediaStore.MediaColumns.IS_PENDING, 0);
            getContentResolver().update(out, done, null, null);
        } else {
            java.io.File dir = new java.io.File(Environment.getExternalStoragePublicDirectory(
                    Environment.DIRECTORY_PICTURES), "PDF Kit");
            if (!dir.exists()) dir.mkdirs();
            java.io.File f = new java.io.File(dir, displayName);
            try (OutputStream os = new java.io.FileOutputStream(f)) {
                bmp.compress(Bitmap.CompressFormat.JPEG, 90, os);
            }
            android.media.MediaScannerConnection.scanFile(this,
                    new String[]{f.getAbsolutePath()}, new String[]{"image/jpeg"}, null);
        }
    }
}
