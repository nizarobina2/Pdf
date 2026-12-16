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

import java.util.ArrayList;
import java.util.List;

public class SplitActivity extends BaseActivity {

    private Uri uri;
    private int pageCount;
    private ActivityResultLauncher<String[]> picker;
    private TextView fileName;
    private RadioGroup modeGroup;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_split);

        com.google.android.material.appbar.MaterialToolbar toolbar = findViewById(R.id.toolbar);
        setupToolbar(toolbar);
        ((TextView) findViewById(R.id.title)).setText(R.string.split_pdf);

        fileName = findViewById(R.id.file_name);
        modeGroup = findViewById(R.id.mode_group);

        picker = registerForActivityResult(new ActivityResultContracts.OpenMultipleDocuments(), uris -> {
            if (uris != null && !uris.isEmpty()) {
                setFile(uris.get(0));
            }
        });

        findViewById(R.id.pick).setOnClickListener(v -> picker.launch(new String[]{"application/pdf"}));

        android.widget.EditText ranges = findViewById(R.id.ranges);
        android.widget.EditText batch = findViewById(R.id.batch);
        ranges.setVisibility(android.view.View.GONE);
        batch.setVisibility(android.view.View.GONE);
        modeGroup.setOnCheckedChangeListener((g, id) -> {
            ranges.setVisibility(id == R.id.mode_range ? android.view.View.VISIBLE : android.view.View.GONE);
            batch.setVisibility(id == R.id.mode_chunk ? android.view.View.VISIBLE : android.view.View.GONE);
        });

        MaterialButton splitBtn = findViewById(R.id.split_btn);
        splitBtn.setOnClickListener(v -> split());

        uri = getIntent().getData();
        if (uri != null) {
            setFile(uri);
        } else {
            picker.launch(new String[]{"application/pdf"});
        }
    }

    private void setFile(Uri u) {
        uri = u;
        fileName.setText(PdfLibrary.queryName(this, u));
        showProgress(getString(R.string.processing));
        PdfKitApp.io().execute(() -> {
            try {
                pageCount = PdfOps.pageCount(this, u);
                runOnUiThread(() -> {
                    hideProgress();
                    ((TextView) findViewById(R.id.page_info))
                            .setText(getString(R.string.pages, pageCount));
                });
            } catch (Exception e) {
                runOnUiThread(() -> {
                    hideProgress();
                    Ui.toast(this, getString(R.string.open_file_failed));
                });
            }
        });
    }

    private void split() {
        if (uri == null || pageCount == 0) return;
        int mode = modeGroup.getCheckedRadioButtonId();
        String rangesText = null;
        int batch = 1;
        boolean every = mode == R.id.mode_every;
        boolean chunks = mode == R.id.mode_chunk;
        if (mode == R.id.mode_range) {
            rangesText = ((android.widget.EditText) findViewById(R.id.ranges)).getText().toString();
            if (rangesText.trim().isEmpty()) {
                Ui.toast(this, getString(R.string.pages_hint));
                return;
            }
        } else if (chunks) {
            String b = ((android.widget.EditText) findViewById(R.id.batch)).getText().toString();
            try {
                batch = Math.max(1, Integer.parseInt(b.trim()));
            } catch (Exception e) {
                batch = 1;
            }
        }

        List<int[]> groups = new ArrayList<>();
        if (every) {
            for (int i = 0; i < pageCount; i++) groups.add(new int[]{i});
        } else if (chunks) {
            for (int i = 0; i < pageCount; i += batch) {
                int end = Math.min(pageCount, i + batch);
                int[] g = new int[end - i];
                for (int k = 0; k < g.length; k++) g[k] = i + k;
                groups.add(g);
            }
        } else {
            try {
                for (String part : rangesText.split(",")) {
                    part = part.trim();
                    if (part.isEmpty()) continue;
                    if (part.contains("-")) {
                        String[] se = part.split("-");
                        int a = Integer.parseInt(se[0].trim()) - 1;
                        int b = Integer.parseInt(se[1].trim()) - 1;
                        a = Math.max(0, a);
                        b = Math.min(pageCount - 1, b);
                        if (b >= a) {
                            int[] g = new int[b - a + 1];
                            for (int k = 0; k < g.length; k++) g[k] = a + k;
                            groups.add(g);
                        }
                    } else {
                        int p = Integer.parseInt(part) - 1;
                        if (p >= 0 && p < pageCount) groups.add(new int[]{p});
                    }
                }
            } catch (NumberFormatException e) {
                Ui.toast(this, getString(R.string.pages_hint));
                return;
            }
        }

        List<int[]> finalGroups = groups;
        showProgress(getString(R.string.saving));
        String base = PdfLibrary.queryName(this, uri).replaceAll("(?i)\\.pdf$", "");
        PdfKitApp.io().execute(() -> {
            try {
                int part = 1;
                for (int[] g : finalGroups) {
                    PdfOps.Request req = new PdfOps.Request();
                    req.dpi = 150;
                    req.jpegQuality = 0;
                    for (int p : g) req.pages.add(new com.pdfkit.app.pdf.PageRef(uri, p, 0));
                    PdfLibrary.Output out = PdfLibrary.createOutput(this,
                            getString(R.string.split_name, base, part++), "application/pdf");
                    PdfOps.transform(this, req, out.stream);
                    PdfLibrary.finishOutput(this, out);
                }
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
