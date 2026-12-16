package com.pdfkit.app.ui;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.pdfkit.app.PdfKitApp;
import com.pdfkit.app.R;
import com.pdfkit.app.data.PdfLibrary;
import com.pdfkit.app.pdf.PdfOps;
import com.pdfkit.app.pdf.PdfText;
import com.pdfkit.app.util.Ui;

import java.io.OutputStream;
import java.nio.charset.StandardCharsets;

public class ExtractTextActivity extends BaseActivity {

    private Uri uri;
    private String text;
    private String baseName;
    private ActivityResultLauncher<String[]> picker;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_extract_text);

        MaterialToolbar toolbar = findViewById(R.id.toolbar);
        setupToolbar(toolbar);

        picker = registerForActivityResult(new ActivityResultContracts.OpenMultipleDocuments(), uris -> {
            if (uris != null && !uris.isEmpty()) setFile(uris.get(0));
        });

        findViewById(R.id.pick).setOnClickListener(v -> {
            text = null;
            ((TextView) findViewById(R.id.text_out)).setText("");
            ((TextView) findViewById(R.id.file_name)).setText(R.string.select_pdfs);
            ((TextView) findViewById(R.id.page_info)).setText("");
            picker.launch(new String[]{"application/pdf"});
        });

        findViewById(R.id.save_btn).setOnClickListener(v -> save());
        findViewById(R.id.share_btn).setOnClickListener(v -> share());

        uri = getIntent().getData();
        if (uri != null) {
            setFile(uri);
        } else {
            picker.launch(new String[]{"application/pdf"});
        }
    }

    private void setFile(Uri u) {
        uri = u;
        String name = PdfLibrary.queryName(this, u);
        baseName = name != null && name.toLowerCase().endsWith(".pdf")
                ? name.substring(0, name.length() - 4) : (name == null ? "document" : name);
        ((TextView) findViewById(R.id.file_name)).setText(name);
        ((TextView) findViewById(R.id.text_out)).setText("");
        findViewById(R.id.save_btn).setEnabled(false);
        findViewById(R.id.share_btn).setEnabled(false);
        showProgress(getString(R.string.extracting));
        PdfKitApp.io().execute(() -> {
            try {
                int pages = PdfOps.pageCount(this, u);
                String t = PdfText.extractAll(this, u, null, null);
                runOnUiThread(() -> {
                    hideProgress();
                    text = t == null ? "" : t.trim();
                    ((TextView) findViewById(R.id.page_info))
                            .setText(getString(R.string.pages, pages));
                    TextView out = findViewById(R.id.text_out);
                    if (text.isEmpty()) {
                        out.setText(R.string.extract_empty);
                    } else {
                        out.setText(text);
                        findViewById(R.id.save_btn).setEnabled(true);
                        findViewById(R.id.share_btn).setEnabled(true);
                    }
                });
            } catch (com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException e) {
                runOnUiThread(() -> {
                    hideProgress();
                    Ui.toast(this, getString(R.string.decrypt_msg));
                });
            } catch (Exception e) {
                runOnUiThread(() -> {
                    hideProgress();
                    Ui.error(this, e);
                });
            }
        });
    }

    private void save() {
        if (text == null || text.isEmpty()) return;
        showProgress(getString(R.string.processing));
        PdfKitApp.io().execute(() -> {
            try {
                PdfLibrary.Output out = PdfLibrary.createOutput(this, baseName + ".txt", "text/plain");
                try (OutputStream os = out.stream) {
                    os.write(text.getBytes(StandardCharsets.UTF_8));
                }
                PdfLibrary.finishOutput(this, out);
                runOnUiThread(() -> {
                    hideProgress();
                    Ui.toast(this, getString(R.string.text_saved));
                });
            } catch (Exception e) {
                runOnUiThread(() -> {
                    hideProgress();
                    Ui.error(this, e);
                });
            }
        });
    }

    private void share() {
        if (text == null || text.isEmpty()) return;
        Intent i = new Intent(Intent.ACTION_SEND);
        i.setType("text/plain");
        i.putExtra(Intent.EXTRA_SUBJECT, baseName + ".txt");
        i.putExtra(Intent.EXTRA_TEXT, text);
        startActivity(Intent.createChooser(i, getString(R.string.share)));
    }
}
