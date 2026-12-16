package com.pdfkit.app.ui;

import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;

import com.google.android.material.button.MaterialButton;
import com.pdfkit.app.PdfKitApp;
import com.pdfkit.app.R;
import com.pdfkit.app.data.PdfLibrary;
import com.pdfkit.app.pdf.PdfOps;
import com.pdfkit.app.util.Ui;

public class WatermarkActivity extends BaseActivity {

    private Uri uri;
    private ActivityResultLauncher<String[]> picker;
    private EditText text;
    private SeekBar opacityBar, sizeBar, angleBar;
    private TextView opacityLabel, sizeLabel, angleLabel;
    private Switch tiledSwitch;
    private ImageView preview;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_watermark);

        com.google.android.material.appbar.MaterialToolbar toolbar = findViewById(R.id.toolbar);
        setupToolbar(toolbar);
        ((TextView) findViewById(R.id.title)).setText(R.string.watermark_pdf);

        text = findViewById(R.id.wm_text);
        opacityBar = findViewById(R.id.opacity);
        sizeBar = findViewById(R.id.size);
        angleBar = findViewById(R.id.angle);
        opacityLabel = findViewById(R.id.opacity_label);
        sizeLabel = findViewById(R.id.size_label);
        angleLabel = findViewById(R.id.angle_label);
        tiledSwitch = findViewById(R.id.tiled);
        preview = findViewById(R.id.preview);

        text.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {
            }

            public void onTextChanged(CharSequence s, int a, int b, int c) {
            }

            public void afterTextChanged(android.text.Editable s) {
                updatePreview();
            }
        });

        android.widget.SeekBar.OnSeekBarChangeListener l = new android.widget.SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar sb, int p, boolean b) {
                opacityLabel.setText(opacityBar.getProgress() + 10 + "%");
                sizeLabel.setText(sizeBar.getProgress() + 24 + " pt");
                angleLabel.setText((angleBar.getProgress() - 90) + "°");
                updatePreview();
            }

            public void onStartTrackingTouch(SeekBar sb) {
            }

            public void onStopTrackingTouch(SeekBar sb) {
            }
        };
        opacityBar.setOnSeekBarChangeListener(l);
        sizeBar.setOnSeekBarChangeListener(l);
        angleBar.setOnSeekBarChangeListener(l);
        tiledSwitch.setOnCheckedChangeListener((b, c) -> updatePreview());

        picker = registerForActivityResult(new ActivityResultContracts.OpenMultipleDocuments(), uris -> {
            if (uris != null && !uris.isEmpty()) setFile(uris.get(0));
        });
        findViewById(R.id.pick).setOnClickListener(v -> picker.launch(new String[]{"application/pdf"}));
        findViewById(R.id.apply_btn).setOnClickListener(v -> apply());

        uri = getIntent().getData();
        if (uri != null) {
            setFile(uri);
        } else {
            picker.launch(new String[]{"application/pdf"});
        }
    }

    private int alpha() {
        return opacityBar.getProgress() + 10;
    }

    private float size() {
        return sizeBar.getProgress() + 24;
    }

    private float angle() {
        return angleBar.getProgress() - 90;
    }

    private void setFile(Uri u) {
        uri = u;
        ((TextView) findViewById(R.id.file_name)).setText(PdfLibrary.queryName(this, u));
        updatePreview();
    }

    private void updatePreview() {
        if (uri == null) return;
        final String t = text.getText().toString();
        if (t.trim().isEmpty()) return;
        final int a = alpha();
        final float sz = size();
        final float an = angle();
        final boolean tiled = tiledSwitch.isChecked();
        PdfKitApp.io().execute(() -> {
            Bitmap base = null;
            try {
                base = PdfOps.renderPage(this, uri, 0, 360);
            } catch (Exception ignored) {
            }
            if (base == null) return;
            float scale = base.getWidth() / 595f;
            Bitmap copy = base.copy(base.getConfig(), true);
            base.recycle();
            PdfOps.drawWatermarkPreview(copy, t, Math.round(a * 2.2f), sz * scale, an, tiled);
            runOnUiThread(() -> preview.setImageBitmap(copy));
        });
    }

    private void apply() {
        if (uri == null) return;
        String t = text.getText().toString().trim();
        if (t.isEmpty()) {
            Ui.toast(this, getString(R.string.watermark_text));
            return;
        }
        showProgress(getString(R.string.processing));
        PdfOps.Request req = new PdfOps.Request();
        req.dpi = 150;
        req.jpegQuality = 0;
        req.watermarkText = t;
        req.watermarkAlpha = Math.min(90, alpha() * 2);
        req.watermarkSize = size();
        req.watermarkAngle = angle();
        req.watermarkTiled = tiledSwitch.isChecked();
        int n;
        try {
            n = PdfOps.pageCount(this, uri);
        } catch (Exception e) {
            hideProgress();
            Ui.toast(this, getString(R.string.open_file_failed));
            return;
        }
        for (int i = 0; i < n; i++) req.pages.add(new com.pdfkit.app.pdf.PageRef(uri, i, 0));
        String base = PdfLibrary.queryName(this, uri).replaceAll("(?i)\\.pdf$", "");
        PdfKitApp.io().execute(() -> {
            try {
                PdfLibrary.Output out = PdfLibrary.createOutput(this,
                        getString(R.string.watermarked_name, base), "application/pdf");
                PdfOps.transform(this, req, out.stream);
                PdfLibrary.finishOutput(this, out);
                runOnUiThread(() -> {
                    hideProgress();
                    Ui.toast(this, getString(R.string.done_message));
                    finish();
                });
            } catch (Exception e) {
                runOnUiThread(() -> {
                    hideProgress();
                    Ui.error(this, e);
                });
            }
        });
    }
}
