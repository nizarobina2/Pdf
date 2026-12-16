package com.pdfkit.app.ui;

import android.graphics.pdf.PdfRenderer;
import android.net.Uri;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.pdfkit.app.PdfKitApp;
import com.pdfkit.app.R;
import com.pdfkit.app.data.PdfLibrary;
import com.pdfkit.app.pdf.PdfOps;
import com.pdfkit.app.util.Prefs;import com.pdfkit.app.util.Ui;

import java.io.OutputStream;
import java.util.Locale;

public class ViewerActivity extends BaseActivity {

    private PageRenderer pageRenderer;
    private ViewerAdapter adapter;
    private RecyclerView pages;
    private TextView indicator;
    private String fileName;
    private Uri uri;
    private int pageCount;
    private boolean night;
    private int viewRotation;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_viewer);

        uri = getIntent().getData();
        fileName = getIntent().getStringExtra("name");
        if (fileName == null && uri != null) fileName = PdfLibrary.queryName(this, uri);

        indicator = findViewById(R.id.page_indicator);
        pages = findViewById(R.id.pages);
        TextView title = findViewById(R.id.title);
        title.setText(fileName);

        try {
            pageRenderer = new PageRenderer(this, uri);
            pageCount = pageRenderer.getPageCount();
        } catch (SecurityException e) {
            Ui.toast(this, getString(R.string.encrypted_pdf));
            finish();
            return;
        } catch (Exception e) {
            Ui.toast(this, getString(R.string.open_file_failed));
            finish();
            return;
        }

        int screenW = getResources().getDisplayMetrics().widthPixels;
        final int renderW = screenW;
        adapter = new ViewerAdapter(pageRenderer, screenW);
        LinearLayoutManager lm = new LinearLayoutManager(this, LinearLayoutManager.VERTICAL, false);
        pages.setLayoutManager(lm);
        pages.setAdapter(adapter);

        pages.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override
            public void onScrolled(@NonNull RecyclerView rv, int dx, int dy) {
                int first = lm.findFirstVisibleItemPosition();
                indicator.setText(getString(R.string.page_x_of_y, first + 1, pageCount));
                Prefs.setLastViewerPage(ViewerActivity.this, uri.toString(), first);
                if (first + 1 < pageCount) pageRenderer.prefetch(first + 1, renderW);
            }
        });

        int last = Prefs.getLastViewerPage(this, uri.toString());
        if (last > 0 && last < pageCount) {
            pages.scrollToPosition(last);
            indicator.setText(getString(R.string.page_x_of_y, last + 1, pageCount));
        } else {
            indicator.setText(getString(R.string.page_x_of_y, 1, pageCount));
        }

        findViewById(R.id.back).setOnClickListener(v -> finish());
        findViewById(R.id.btn_rotate).setOnClickListener(v -> {
            viewRotation = (viewRotation + 90) % 360;
            Toast.makeText(this, viewRotation + "°", Toast.LENGTH_SHORT).show();
            applyRotation();
        });
        findViewById(R.id.btn_night).setOnClickListener(v -> {
            night = !night;
            adapter.setNight(night);
        });
        findViewById(R.id.btn_more).setOnClickListener(v -> showMenu());
    }

    private void applyRotation() {
        for (int i = 0; i < pages.getChildCount(); i++) {
            View child = pages.getChildAt(i);
            child.setRotation(viewRotation);
            child.animate().rotation(viewRotation).setDuration(0).start();
        }
        pages.postInvalidateOnAnimation();
    }

    private void showMenu() {
        String[] items = {
                getString(R.string.go_to_page),
                getString(R.string.print),
                getString(R.string.share),
                getString(R.string.details)
        };
        new MaterialAlertDialogBuilder(this)
                .setItems(items, (d, which) -> {
                    if (which == 0) showJumpDialog();
                    else if (which == 1) print();
                    else if (which == 2) PdfLibrary.sharePdf(this, uri);
                    else showDetails();
                })
                .show();
    }

    private void showJumpDialog() {
        View v = LayoutInflater.from(this).inflate(android.R.layout.simple_list_item_1, null);
        final com.google.android.material.textfield.TextInputEditText input =
                new com.google.android.material.textfield.TextInputEditText(this);
        input.setHint(getString(R.string.jump_hint, pageCount));
        input.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        android.widget.FrameLayout holder = new android.widget.FrameLayout(this);
        int pad = (int) (getResources().getDisplayMetrics().density * 24);
        holder.setPadding(pad, pad / 2, pad, 0);
        holder.addView(input, new android.widget.FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.go_to_page)
                .setView(holder)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.done, (d, w) -> {
                    try {
                        int p = Integer.parseInt(input.getText().toString().trim()) - 1;
                        if (p >= 0 && p < pageCount) pages.scrollToPosition(p);
                    } catch (Exception ignored) {
                    }
                })
                .show();
    }

    private void showDetails() {
        long size = PdfLibrary.querySize(this, uri);
        new MaterialAlertDialogBuilder(this)
                .setTitle(fileName)
                .setMessage(getString(R.string.pages, pageCount) + "\n" + Ui.formatSize(size))
                .setPositiveButton(R.string.done, null)
                .show();
    }

    private void print() {
        android.print.PrintManager pm = (android.print.PrintManager) getSystemService(PRINT_SERVICE);
        String jobName = fileName == null ? "PDF Kit" : fileName;
        pm.print(jobName, new PdfPrintAdapter(), new android.print.PrintAttributes.Builder().build());
    }

    private class PdfPrintAdapter extends android.print.PrintDocumentAdapter {

        @Override
        public void onLayout(android.print.PrintAttributes old, android.print.PrintAttributes nw,
                             android.os.CancellationSignal sig,
                             android.print.PrintDocumentAdapter.LayoutResultCallback cb, Bundle extras) {
            if (sig.isCanceled()) {
                cb.onLayoutCancelled();
                return;
            }
            android.print.PrintDocumentInfo info = new android.print.PrintDocumentInfo.Builder(fileName)
                    .setContentType(android.print.PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                    .setPageCount(pageCount)
                    .build();
            cb.onLayoutFinished(info, true);
        }

        @Override
        public void onWrite(android.print.PageRange[] ranges, android.os.ParcelFileDescriptor dst,
                            android.os.CancellationSignal sig,
                            android.print.PrintDocumentAdapter.WriteResultCallback cb) {
            PdfOps.Request req = new PdfOps.Request();
            req.dpi = 200;
            req.jpegQuality = 0;
            for (int i = 0; i < pageCount; i++) {
                req.pages.add(new com.pdfkit.app.pdf.PageRef(uri, i, 0));
            }
            try (OutputStream os = new java.io.FileOutputStream(dst.getFileDescriptor())) {
                PdfOps.transform(ViewerActivity.this, req, os);
                cb.onWriteFinished(new android.print.PageRange[]{android.print.PageRange.ALL_PAGES});
            } catch (Exception e) {
                cb.onWriteFailed(e.getMessage());
            }
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (pageRenderer != null) pageRenderer.close();
    }
}
