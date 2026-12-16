package com.pdfkit.app.ui;

import android.net.Uri;
import android.os.Bundle;
import android.widget.RadioGroup;
import android.widget.TextView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;

import com.google.android.material.button.MaterialButton;
import com.pdfkit.app.PdfKitApp;
import com.pdfkit.app.R;
import com.pdfkit.app.data.PdfLibrary;
import com.pdfkit.app.pdf.PdfOps;
import com.pdfkit.app.util.Ui;

public class CompressActivity extends BaseActivity {

    private Uri uri;
    private int pageCount;
    private long originalSize;
    private ActivityResultLauncher<String[]> picker;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_compress);

        com.google.android.material.appbar.MaterialToolbar toolbar = findViewById(R.id.toolbar);
        setupToolbar(toolbar);
        ((TextView) findViewById(R.id.title)).setText(R.string.compress_pdf);

        picker = registerForActivityResult(new ActivityResultContracts.OpenMultipleDocuments(), uris -> {
            if (uris != null && !uris.isEmpty()) setFile(uris.get(0));
        });

        findViewById(R.id.pick).setOnClickListener(v -> picker.launch(new String[]{"application/pdf"}));

        findViewById(R.id.compress_btn).setOnClickListener(v -> compress());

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
                originalSize = PdfLibrary.querySize(this, u);
                runOnUiThread(() -> {
                    hideProgress();
                    ((TextView) findViewById(R.id.page_info)).setText(getString(R.string.pages, pageCount));
                    ((TextView) findViewById(R.id.size_info)).setText(
                            getString(R.string.original_size, Ui.formatSize(originalSize)));
                });
            } catch (Exception e) {
                runOnUiThread(() -> {
                    hideProgress();
                    Ui.toast(this, getString(R.string.open_file_failed));
                });
            }
        });
    }

    private void compress() {
        if (uri == null || pageCount == 0) return;
        int id = ((RadioGroup) findViewById(R.id.level_group)).getCheckedRadioButtonId();
        int dpi = 130;
        int q = 60;
        if (id == R.id.level_high) {
            dpi = 150;
            q = 80;
        } else if (id == R.id.level_low) {
            dpi = 90;
            q = 40;
        }

        final int fDpi = dpi;
        final int fQ = q;
        showProgress(getString(R.string.processing));
        PdfOps.Request req = new PdfOps.Request();
        req.dpi = fDpi;
        req.jpegQuality = fQ;
        for (int i = 0; i < pageCount; i++) {
            req.pages.add(new com.pdfkit.app.pdf.PageRef(uri, i, 0));
        }
        String base = PdfLibrary.queryName(this, uri).replaceAll("(?i)\\.pdf$", "");
        PdfKitApp.io().execute(() -> {
            try {
                PdfLibrary.Output out = PdfLibrary.createOutput(this,
                        getString(R.string.compressed_name, base), "application/pdf");
                PdfOps.transform(this, req, out.stream);
                PdfLibrary.finishOutput(this, out);
                long newSize = PdfLibrary.querySize(this, out.pendingUri != null ? out.pendingUri : uri);
                runOnUiThread(() -> {
                    hideProgress();
                    String msg = getString(R.string.result_size, Ui.formatSize(newSize));
                    Ui.confirm(this, getString(R.string.done_message), msg, () -> finish());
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
