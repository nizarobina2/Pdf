package com.pdfkit.app.ui;

import android.graphics.Bitmap;
import android.graphics.pdf.PdfRenderer;
import android.net.Uri;
import android.os.Bundle;
import android.os.ParcelFileDescriptor;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.slider.Slider;
import com.pdfkit.app.PdfKitApp;
import com.pdfkit.app.R;
import com.pdfkit.app.data.PdfLibrary;
import com.pdfkit.app.pdf.PdfOps;
import com.pdfkit.app.pdf.PdfText;
import com.pdfkit.app.util.Prefs;
import com.pdfkit.app.util.Ui;
import com.tom_roush.pdfbox.pdmodel.PDDocument;

import java.io.File;
import java.io.OutputStream;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class ViewerActivity extends BaseActivity {

    private PageRenderer pageRenderer;
    private ViewerAdapter adapter;
    private RecyclerView pages;
    private RecyclerView thumbs;
    private ThumbAdapter thumbAdapter;
    private Slider slider;
    private View topBar, bottomBar;
    private TextView indicator, title;
    private boolean chrome = true;
    private boolean night;
    private boolean encrypted;

    private Uri uri;
    private String fileName;
    private int pageCount;
    private int viewRotation;

    private String password;
    private File decryptedFile;
    private PDDocument pdfDoc;
    private final Map<Integer, String> textCache = new HashMap<>();

    private int renderW;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_viewer);

        uri = getIntent().getData();
        fileName = getIntent().getStringExtra("name");
        if (fileName == null && uri != null) fileName = PdfLibrary.queryName(this, uri);

        indicator = findViewById(R.id.page_indicator);
        pages = findViewById(R.id.pages);
        thumbs = findViewById(R.id.thumbs);
        slider = findViewById(R.id.page_slider);
        topBar = findViewById(R.id.top_bar);
        bottomBar = findViewById(R.id.bottom_bar);
        title = findViewById(R.id.title);
        title.setText(fileName);

        WindowInsetsControllerCompat insets = WindowCompat
                .getInsetsController(getWindow(), getWindow().getDecorView());
        insets.setSystemBarsBehavior(
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);

        renderW = getResources().getDisplayMetrics().widthPixels;

        if (!openRenderer()) {
            finish();
            return;
        }

        adapter = new ViewerAdapter(pageRenderer, renderW);
        LinearLayoutManager lm = new LinearLayoutManager(this, LinearLayoutManager.VERTICAL, false);
        pages.setLayoutManager(lm);
        pages.setAdapter(adapter);

        thumbAdapter = new ThumbAdapter();
        thumbs.setLayoutManager(new LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false));
        thumbs.setAdapter(thumbAdapter);

        slider.setValueFrom(1);
        slider.setValueTo(Math.max(1, pageCount));
        slider.addOnChangeListener((s, value, fromUser) -> {
            if (fromUser) jumpTo((int) value - 1, false);
        });

        pages.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override
            public void onScrolled(@NonNull RecyclerView rv, int dx, int dy) {
                int first = lm.findFirstVisibleItemPosition();
                indicator.setText(getString(R.string.page_x_of_y, first + 1, pageCount));
                Prefs.setLastViewerPage(ViewerActivity.this, uri.toString(), first);
                slider.setValue(first + 1);
                thumbAdapter.highlight(first);
                if (first + 1 < pageCount) pageRenderer.prefetch(first + 1, renderW);
            }
        });

        int last = Prefs.getLastViewerPage(this, uri.toString());
        if (last > 0 && last < pageCount) {
            jumpTo(last, false);
        } else {
            indicator.setText(getString(R.string.page_x_of_y, 1, pageCount));
        }

        findViewById(R.id.back).setOnClickListener(v -> finish());
        findViewById(R.id.btn_thumbs).setOnClickListener(v -> {
            boolean show = thumbs.getVisibility() != View.VISIBLE;
            thumbs.setVisibility(show ? View.VISIBLE : View.GONE);
            if (show) {
                int pos = ((LinearLayoutManager) pages.getLayoutManager())
                        .findFirstVisibleItemPosition();
                thumbAdapter.loadAround(pos);
            }
        });
        findViewById(R.id.btn_outline).setOnClickListener(v -> showOutline());
        findViewById(R.id.btn_search).setOnClickListener(v -> showSearch());
        findViewById(R.id.btn_more).setOnClickListener(v -> showMenu());
    }

    private boolean openRenderer() {
        try {
            pageRenderer = new PageRenderer(this, uri);
            pageCount = pageRenderer.getPageCount();
            encrypted = false;
            return true;
        } catch (SecurityException e) {
            return openWithPassword();
        } catch (Exception e) {
            Ui.toast(this, getString(R.string.open_file_failed));
            return false;
        }
    }

    private boolean openWithPassword() {
        final EditText input = new EditText(this);
        input.setHint(R.string.password_hint);
        input.setInputType(android.text.InputType.TYPE_CLASS_TEXT
                | android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
        android.widget.FrameLayout holder = new android.widget.FrameLayout(this);
        int pad = (int) (getResources().getDisplayMetrics().density * 24);
        holder.setPadding(pad, pad / 2, pad, 0);
        holder.addView(input, new android.widget.FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.decrypt_title)
                .setMessage(R.string.decrypt_msg)
                .setView(holder)
                .setCancelable(false)
                .setNegativeButton(R.string.cancel, (d, w) -> finish())
                .setPositiveButton(R.string.done, (d, w) -> {
                    String pw = input.getText().toString();
                    PdfKitApp.io().execute(() -> {
                        try {
                            decryptedFile = PdfText.decryptToCache(this, uri, pw);
                            password = pw;
                            encrypted = true;
                            runOnUiThread(() -> {
                                try {
                                    pageRenderer = new PageRenderer(this,
                                            Uri.fromFile(decryptedFile));
                                    pageCount = pageRenderer.getPageCount();
                                    adapter = new ViewerAdapter(pageRenderer, renderW);
                                    pages.setAdapter(adapter);
                                    slider.setValueFrom(1);
                                    slider.setValueTo(Math.max(1, pageCount));
                                    jumpTo(0, false);
                                } catch (Exception e) {
                                    Ui.toast(this, getString(R.string.open_file_failed));
                                    finish();
                                }
                            });
                        } catch (Exception e) {
                            runOnUiThread(() -> {
                                Ui.toast(this, getString(R.string.wrong_password));
                                finish();
                            });
                        }
                    });
                })
                .show();
        return true;
    }

    private void jumpTo(int index, boolean animate) {
        if (index < 0 || index >= pageCount) return;
        if (animate) {
            pages.smoothScrollToPosition(index);
        } else {
            pages.scrollToPosition(index);
        }
        indicator.setText(getString(R.string.page_x_of_y, index + 1, pageCount));
        slider.setValue(index + 1);
        thumbAdapter.highlight(index);
    }

    private void toggleChrome() {
        chrome = !chrome;
        topBar.setVisibility(chrome ? View.VISIBLE : View.GONE);
        bottomBar.setVisibility(chrome ? View.VISIBLE : View.GONE);
        if (thumbs.getVisibility() == View.VISIBLE) {
            thumbs.setVisibility(chrome ? View.VISIBLE : View.GONE);
        }
        WindowInsetsControllerCompat insets = WindowCompat
                .getInsetsController(getWindow(), getWindow().getDecorView());
        if (chrome) {
            insets.show(WindowInsetsCompat.Type.statusBars());
        } else {
            insets.hide(WindowInsetsCompat.Type.statusBars());
        }
    }

    private void ensurePdfDoc() throws Exception {
        if (pdfDoc != null) return;
        pdfDoc = PdfText.load(this, uri, password);
    }

    private void showOutline() {
        showProgress(getString(R.string.processing));
        PdfKitApp.io().execute(() -> {
            List<PdfText.OutlineNode> outline = null;
            try {
                ensurePdfDoc();
                outline = PdfText.outline(pdfDoc);
            } catch (Exception ignored) {
            }
            final List<PdfText.OutlineNode> result = outline;
            runOnUiThread(() -> {
                hideProgress();
                if (result == null || result.isEmpty()) {
                    Ui.toast(this, getString(R.string.no_outline));
                    return;
                }
                String[] titles = new String[result.size()];
                for (int i = 0; i < result.size(); i++) {
                    titles[i] = (result.get(i).pageIndex + 1) + "  ·  " + result.get(i).title;
                }
                new MaterialAlertDialogBuilder(this)
                        .setTitle(R.string.outline)
                        .setItems(titles, (d, w) -> jumpTo(result.get(w).pageIndex, true))
                        .setPositiveButton(R.string.done, null)
                        .show();
            });
        });
    }

    private void showSearch() {
        final EditText input = new EditText(this);
        input.setHint(R.string.search_doc_hint);
        input.setInputType(android.text.InputType.TYPE_CLASS_TEXT);
        android.widget.FrameLayout holder = new android.widget.FrameLayout(this);
        int pad = (int) (getResources().getDisplayMetrics().density * 24);
        holder.setPadding(pad, pad / 2, pad, 0);
        holder.addView(input, new android.widget.FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.search_doc)
                .setView(holder)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.done, (d, w) -> {
                    String q = input.getText().toString().trim();
                    if (!q.isEmpty()) runSearch(q);
                })
                .show();
    }

    private void runSearch(String query) {
        showProgress(getString(R.string.searching_doc));
        PdfKitApp.io().execute(() -> {
            List<PdfText.TextMatch> matches = null;
            try {
                ensurePdfDoc();
                matches = PdfText.search(pdfDoc, query, pageCount, null);
            } catch (Exception ignored) {
            }
            final List<PdfText.TextMatch> result = matches;
            runOnUiThread(() -> {
                hideProgress();
                if (result == null || result.isEmpty()) {
                    Ui.toast(this, getString(R.string.no_matches));
                    return;
                }
                String[] rows = new String[result.size()];
                for (int i = 0; i < result.size(); i++) {
                    rows[i] = (result.get(i).pageIndex + 1) + "  ·  " + result.get(i).snippet;
                }
                new MaterialAlertDialogBuilder(this)
                        .setTitle(getString(R.string.search_doc) + " — " + query)
                        .setItems(rows, (d, w) -> jumpTo(result.get(w).pageIndex, true))
                        .setPositiveButton(R.string.done, null)
                        .show();
            });
        });
    }

    private void showMenu() {
        String[] items = {
                night ? getString(R.string.night_mode) + " ✓" : getString(R.string.night_mode),
                viewRotation == 0 ? getString(R.string.rotate_view) : viewRotation + "°",
                getString(R.string.print),
                getString(R.string.share),
                getString(R.string.details)
        };
        new MaterialAlertDialogBuilder(this)
                .setItems(items, (d, which) -> {
                    if (which == 0) {
                        night = !night;
                        adapter.setNight(night);
                    } else if (which == 1) {
                        viewRotation = (viewRotation + 90) % 360;
                        applyRotation();
                    } else if (which == 2) {
                        print();
                    } else if (which == 3) {
                        PdfLibrary.sharePdf(this, uri);
                    } else {
                        showDetails();
                    }
                })
                .show();
    }

    private void applyRotation() {
        for (int i = 0; i < pages.getChildCount(); i++) {
            pages.getChildAt(i).setRotation(viewRotation);
        }
        pages.postInvalidateOnAnimation();
    }

    private void showDetails() {
        long size = PdfLibrary.querySize(this, uri);
        PdfKitApp.io().execute(() -> {
            String[] meta = new String[5];
            try {
                ensurePdfDoc();
                meta = PdfText.metadata(pdfDoc);
            } catch (Exception ignored) {
            }
            final String[] m = meta;
            runOnUiThread(() -> {
                StringBuilder sb = new StringBuilder();
                sb.append(getString(R.string.pages, pageCount)).append('\n');
                sb.append(Ui.formatSize(size));
                if (!m[0].isEmpty()) sb.append("\n\n").append(m[0]);
                if (!m[1].isEmpty()) sb.append('\n').append(m[1]);
                if (!m[3].isEmpty()) sb.append('\n').append(getString(R.string.created_with, m[3]));
                if (!m[4].isEmpty()) sb.append('\n').append(m[4]);
                if (encrypted) sb.append('\n').append(getString(R.string.decrypt_title));
                new MaterialAlertDialogBuilder(this)
                        .setTitle(fileName)
                        .setMessage(sb.toString())
                        .setPositiveButton(R.string.done, null)
                        .show();
            });
        });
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
            Uri src = decryptedFile != null ? Uri.fromFile(decryptedFile) : uri;
            for (int i = 0; i < pageCount; i++) {
                req.pages.add(new com.pdfkit.app.pdf.PageRef(src, i, 0));
            }
            try (OutputStream os = new java.io.FileOutputStream(dst.getFileDescriptor())) {
                PdfOps.transform(ViewerActivity.this, req, os);
                cb.onWriteFinished(new android.print.PageRange[]{android.print.PageRange.ALL_PAGES});
            } catch (Exception e) {
                cb.onWriteFailed(e.getMessage());
            }
        }
    }

    private class ThumbAdapter extends RecyclerView.Adapter<ThumbVH> {

        private final android.util.LruCache<Integer, Bitmap> cache =
                new android.util.LruCache<Integer, Bitmap>(12 * 1024 * 1024) {
                    @Override
                    protected int sizeOf(Integer key, Bitmap value) {
                        return value.getByteCount();
                    }
                };
        private final java.util.Set<Integer> loading = new java.util.HashSet<>();
        private int current = -1;

        @NonNull
        @Override
        public ThumbVH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            return new ThumbVH(LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.item_viewer_thumb, parent, false));
        }

        @Override
        public void onBindViewHolder(@NonNull ThumbVH h, int position) {
            h.page = position;
            Bitmap bmp = cache.get(position);
            if (bmp != null) {
                h.thumb.setImageBitmap(bmp);
            } else {
                h.thumb.setImageDrawable(null);
                load(position);
            }
            h.thumb.setPadding(3, 3, 3, 3);
            applyHighlight(h, position == current);
            h.itemView.setOnClickListener(v -> {
                thumbs.setVisibility(View.GONE);
                jumpTo(position, true);
            });
        }

        void load(int page) {
            synchronized (loading) {
                if (loading.contains(page)) return;
                loading.add(page);
            }
            PdfKitApp.io().execute(() -> {
                Bitmap bmp = null;
                try {
                    Uri src = decryptedFile != null ? Uri.fromFile(decryptedFile) : uri;
                    bmp = PdfOps.renderPage(ViewerActivity.this, src, page, 160);
                } catch (Exception ignored) {
                }
                Bitmap f = bmp;
                runOnUiThread(() -> {
                    synchronized (loading) {
                        loading.remove(page);
                    }
                    if (f != null) cache.put(page, f);
                    int first = thumbs.getChildCount() == 0 ? -1
                            : ((LinearLayoutManager) thumbs.getLayoutManager()).findFirstVisibleItemPosition();
                    if (first >= 0) notifyItemRangeChanged(first, thumbs.getChildCount());
                });
            });
        }

        void loadAround(int center) {
            notifyDataSetChanged();
        }

        void highlight(int page) {
            int old = current;
            current = page;
            if (old >= 0 && old != page) notifyItemChanged(old);
            notifyItemChanged(page);
            if (thumbs.getVisibility() == View.VISIBLE) {
                LinearLayoutManager lm = (LinearLayoutManager) thumbs.getLayoutManager();
                if (lm != null) {
                    int first = lm.findFirstCompletelyVisibleItemPosition();
                    int lastV = lm.findLastCompletelyVisibleItemPosition();
                    if (page < first || page > lastV) {
                        lm.scrollToPosition(Math.max(0, page - 3));
                    }
                }
            }
        }

        private void applyHighlight(ThumbVH h, boolean active) {
            h.thumb.setPadding(active ? 2 : 5, active ? 2 : 5, active ? 2 : 5, active ? 2 : 5);
            h.thumb.setBackgroundResource(active ? R.drawable.bg_icon_tile : android.R.color.transparent);
        }

        @Override
        public int getItemCount() {
            return pageCount;
        }
    }

    private static class ThumbVH extends RecyclerView.ViewHolder {
        final android.widget.ImageView thumb;
        int page = -1;

        ThumbVH(@NonNull View v) {
            super(v);
            thumb = v.findViewById(R.id.thumb);
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (pageRenderer != null) pageRenderer.close();
        PdfText.close(pdfDoc);
        pdfDoc = null;
        if (decryptedFile != null) decryptedFile.delete();
    }
}
