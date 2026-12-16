package com.pdfkit.app.ui;

import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.pdf.PdfDocument;
import android.net.Uri;
import android.os.Bundle;
import android.os.ParcelFileDescriptor;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.RadioGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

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
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class ViewerActivity extends BaseActivity {

    private static final int COLOR_RED = 0xFFD1453B;
    private static final int COLOR_BLUE = 0xFF2962FF;
    private static final int COLOR_BLACK = 0xFF1B1B1F;
    private static final int COLOR_GREEN = 0xFF2E7D32;
    private static final int COLOR_YELLOW = 0xFFF9A825;

    private PageRenderer pageRenderer;
    private ViewerAdapter adapter;
    private RecyclerView pages;
    private RecyclerView thumbs;
    private ThumbAdapter thumbAdapter;
    private TextView pagePill;
    private View topBar, editBar;
    private View colorDot;
    private boolean chrome = true;
    private boolean night;

    private Uri uri;
    private String fileName;
    private int pageCount;

    private String password;
    private File decryptedFile;
    private PDDocument pdfDoc;
    private final Map<Integer, String> textCache = new HashMap<>();

    private boolean editMode;
    private int editTool = Annot.PEN;
    private int drawColor = COLOR_RED;
    private final Map<Integer, List<Annot>> annotations = new HashMap<>();

    private int renderW;
    private int lastShownPage = -1;
    private final Runnable hidePill = this::hidePill;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_viewer);

        uri = getIntent().getData();
        fileName = getIntent().getStringExtra("name");
        if (fileName == null && uri != null) fileName = PdfLibrary.queryName(this, uri);

        pages = findViewById(R.id.pages);
        thumbs = findViewById(R.id.thumbs);
        pagePill = findViewById(R.id.page_pill);
        topBar = findViewById(R.id.top_bar);
        editBar = findViewById(R.id.edit_bar);
        colorDot = findViewById(R.id.color_dot);
        android.graphics.drawable.GradientDrawable cd = new android.graphics.drawable.GradientDrawable();
        cd.setShape(android.graphics.drawable.GradientDrawable.OVAL);
        cd.setColor(COLOR_RED);
        colorDot.setBackground(cd);
        ((TextView) findViewById(R.id.title)).setText(fileName);

        WindowInsetsControllerCompat insets = WindowCompat
                .getInsetsController(getWindow(), getWindow().getDecorView());
        insets.setSystemBarsBehavior(
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);

        renderW = getResources().getDisplayMetrics().widthPixels;

        if (!openRenderer()) {
            finish();
            return;
        }
        pageRenderer.setRenderWidth(renderW);
        pageRenderer.warmAspects();

        adapter = new ViewerAdapter(pageRenderer, renderW);
        adapter.setAnnotations(annotations);
        adapter.setTapSink(() -> {
            if (!editMode) toggleChrome();
        });
        adapter.setAnnotSink(new ViewerAdapter.AnnotSink() {
            @Override
            public void onStrokeDone(int page, int type, int color, float width,
                                     List<float[]> pts) {
                if (type == Annot.TEXT) return;
                addAnnot(new Annot(type, color, width, pts), page);
            }

            @Override
            public void onTapAt(int page, float nx, float ny) {
                promptForText(page, nx, ny);
            }
        });
        LinearLayoutManager lm = new LinearLayoutManager(this, LinearLayoutManager.VERTICAL, false);
        pages.setLayoutManager(lm);
        pages.setAdapter(adapter);
        androidx.recyclerview.widget.SimpleItemAnimator anim =
                (androidx.recyclerview.widget.SimpleItemAnimator) pages.getItemAnimator();
        if (anim != null) anim.setSupportsChangeAnimations(false);

        thumbAdapter = new ThumbAdapter();
        thumbs.setLayoutManager(new LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false));
        thumbs.setAdapter(thumbAdapter);

        pages.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override
            public void onScrolled(@NonNull RecyclerView rv, int dx, int dy) {
                int first = lm.findFirstVisibleItemPosition();
                if (first != lastShownPage) {
                    lastShownPage = first;
                    showPill(getString(R.string.page_x_of_y, first + 1, pageCount));
                    Prefs.setLastViewerPage(ViewerActivity.this, uri.toString(), first);
                    thumbAdapter.highlight(first);
                    if (first + 1 < pageCount) pageRenderer.prefetch(first + 1, renderW);
                }
            }
        });

        findViewById(R.id.back).setOnClickListener(v -> finish());
        findViewById(R.id.btn_thumbs).setOnClickListener(v -> {
            boolean show = thumbs.getVisibility() != View.VISIBLE;
            thumbs.setVisibility(show ? View.VISIBLE : View.GONE);
            if (show) {
                int pos = ((LinearLayoutManager) pages.getLayoutManager())
                        .findFirstVisibleItemPosition();
                thumbAdapter.loadAround(pos);
                thumbAdapter.highlight(pos);
            }
        });
        findViewById(R.id.btn_outline).setOnClickListener(v -> showOutline());
        findViewById(R.id.btn_search).setOnClickListener(v -> showSearch());
        findViewById(R.id.btn_edit).setOnClickListener(v -> toggleEditMode());
        findViewById(R.id.btn_more).setOnClickListener(v -> showMenu());

        findViewById(R.id.edit_pen).setOnClickListener(v -> selectTool(Annot.PEN));
        findViewById(R.id.edit_highlight).setOnClickListener(v -> selectTool(Annot.HIGHLIGHT));
        findViewById(R.id.edit_text).setOnClickListener(v -> selectTool(Annot.TEXT));
        findViewById(R.id.edit_undo).setOnClickListener(v -> undoAnnot());
        findViewById(R.id.edit_save).setOnClickListener(v -> saveEdited());
        colorDot.setOnClickListener(v -> showColorPicker());

        int last = Prefs.getLastViewerPage(this, uri.toString());
        if (last > 0 && last < pageCount) {
            jumpTo(last, false);
        } else {
            showPill(getString(R.string.page_x_of_y, 1, pageCount));
        }
    }

    private void showPill(String text) {
        pagePill.setText(text);
        pagePill.animate().cancel();
        pagePill.removeCallbacks(hidePill);
        pagePill.animate().alpha(1f).setDuration(120).start();
        pagePill.postDelayed(hidePill, 900);
    }

    private void hidePill() {
        pagePill.animate().alpha(0f).setDuration(400).start();
    }

    private void jumpTo(int index, boolean animate) {
        if (index < 0 || index >= pageCount) return;
        if (animate) {
            pages.smoothScrollToPosition(index);
        } else {
            pages.scrollToPosition(index);
        }
        showPill(getString(R.string.page_x_of_y, index + 1, pageCount));
        thumbAdapter.highlight(index);
    }

    private void toggleChrome() {
        chrome = !chrome;
        topBar.setVisibility(chrome ? View.VISIBLE : View.GONE);
        if (editBar.getVisibility() == View.VISIBLE) {
            editBar.setVisibility(chrome ? View.VISIBLE : View.GONE);
        }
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

    private void applyDrawState(PageView pv) {
        pv.setDrawMode(editMode, editTool, drawColor,
                editTool == Annot.HIGHLIGHT ? 0.045f : 0.005f);
    }

    private void pushDrawState() {
        adapter.setDrawState(editMode, editTool, drawColor);
        for (int i = 0; i < pages.getChildCount(); i++) {
            View child = pages.getChildAt(i);
            if (child instanceof PageView) applyDrawState((PageView) child);
        }
    }

    private void toggleEditMode() {
        editMode = !editMode;
        editBar.setVisibility(editMode && chrome ? View.VISIBLE : View.GONE);
        selectTool(editTool);
    }

    private void selectTool(int tool) {
        editTool = tool;
        int active = tool == Annot.PEN ? R.id.edit_pen
                : tool == Annot.HIGHLIGHT ? R.id.edit_highlight : R.id.edit_text;
        int[] ids = {R.id.edit_pen, R.id.edit_highlight, R.id.edit_text};
        for (int id : ids) {
            findViewById(id).setBackgroundResource(id == active
                    ? R.drawable.bg_tool_active : android.R.color.transparent);
        }
        ((android.graphics.drawable.GradientDrawable) colorDot.getBackground())
                .setColor(drawColor);
        pushDrawState();
    }

    private void showColorPicker() {
        int[] colors = {COLOR_RED, COLOR_BLUE, COLOR_BLACK, COLOR_GREEN, COLOR_YELLOW};
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(android.view.Gravity.CENTER);
        int pad = (int) (getResources().getDisplayMetrics().density * 20);
        row.setPadding(pad, pad / 2, pad, pad / 2);
        for (int c : colors) {
            View dot = new View(this);
            int ds = (int) (getResources().getDisplayMetrics().density * 32);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ds, ds);
            int m = (int) (getResources().getDisplayMetrics().density * 8);
            lp.setMargins(m, 0, m, 0);
            dot.setLayoutParams(lp);
            android.graphics.drawable.GradientDrawable sw = new android.graphics.drawable.GradientDrawable();
            sw.setShape(android.graphics.drawable.GradientDrawable.OVAL);
            sw.setColor(c);
            dot.setBackground(sw);
            dot.setOnClickListener(v -> {
                drawColor = c;
                ((android.graphics.drawable.GradientDrawable) colorDot.getBackground())
                        .setColor(c);
                pushDrawState();
            });
            row.addView(dot);
        }
        new KitDialog.Builder(this)
                .setTitle(R.string.tool_pen)
                .setView(row)
                .setPositiveButton(R.string.done, null)
                .show();
    }

    private void promptForText(int page, float nx, float ny) {
        final EditText input = new EditText(this);
        input.setHint(R.string.add_text_note);
        input.setInputType(android.text.InputType.TYPE_CLASS_TEXT
                | android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (getResources().getDisplayMetrics().density * 24);
        box.setPadding(pad, pad / 2, pad, 0);
        RadioGroup sizes = new RadioGroup(this);
        sizes.setOrientation(RadioGroup.HORIZONTAL);
        String[] labels = {getString(R.string.small), getString(R.string.medium),
                getString(R.string.large)};
        float[] vals = {0.025f, 0.04f, 0.06f};
        for (int i = 0; i < 3; i++) {
            android.widget.RadioButton rb = new android.widget.RadioButton(this);
            rb.setText(labels[i]);
            rb.setId(100 + i);
            rb.setChecked(i == 1);
            sizes.addView(rb);
        }
        box.addView(input, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        box.addView(sizes, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        final float[] chosen = {vals[1]};
        sizes.setOnCheckedChangeListener((g, id) -> chosen[0] = vals[id - 100]);
        new KitDialog.Builder(this)
                .setTitle(R.string.add_text_note)
                .setView(box)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.done, (d, w) -> {
                    String t = input.getText().toString().trim();
                    if (!t.isEmpty()) {
                        addAnnot(new Annot(Annot.TEXT,
                                drawColor, chosen[0], t, nx, ny), page);
                    }
                })
                .show();
    }

    private void addAnnot(Annot a, int page) {
        List<Annot> list = annotations.get(page);
        if (list == null) {
            list = new ArrayList<>();
            annotations.put(page, list);
        }
        list.add(a);
        adapter.notifyItemChanged(page, "annot");
    }

    private void undoAnnot() {
        LinearLayoutManager lm = (LinearLayoutManager) pages.getLayoutManager();
        if (lm == null) return;
        int page = lm.findFirstVisibleItemPosition();
        List<Annot> list = annotations.get(page);
        if (list != null && !list.isEmpty()) {
            list.remove(list.size() - 1);
            adapter.notifyItemChanged(page, "annot");
        }
    }

    private void saveEdited() {
        boolean any = false;
        for (List<Annot> l : annotations.values()) {
            if (!l.isEmpty()) {
                any = true;
                break;
            }
        }
        if (!any) {
            Ui.toast(this, getString(R.string.tool_save_copy));
            return;
        }
        String base = fileName == null ? "document" : fileName;
        if (base.toLowerCase().endsWith(".pdf")) base = base.substring(0, base.length() - 4);
        final String outName = base + " (edited).pdf";
        final Uri src = decryptedFile != null ? Uri.fromFile(decryptedFile) : uri;
        showProgress(getString(R.string.saving_copy));
        PdfKitApp.io().execute(() -> {
            try {
                PdfLibrary.Output out = PdfLibrary.createOutput(this, outName, "application/pdf");
                flattenAnnotations(src, out.stream);
                PdfLibrary.finishOutput(this, out);
                runOnUiThread(() -> {
                    hideProgress();
                    Ui.toast(this, getString(R.string.saved_copy));
                });
            } catch (Exception e) {
                runOnUiThread(() -> {
                    hideProgress();
                    Ui.error(this, e);
                });
            }
        });
    }

    private void flattenAnnotations(Uri src, OutputStream os) throws Exception {
        PdfDocument doc = new PdfDocument();
        try {
            for (int i = 0; i < pageCount; i++) {
                Bitmap bmp = PdfOps.renderPage(this, src, i, 1400);
                List<Annot> anns = annotations.get(i);
                if (anns != null && !anns.isEmpty()) {
                    Canvas c = new Canvas(bmp);
                    drawAnnotsAt(c, anns, bmp.getWidth(), bmp.getHeight());
                }
                PdfDocument.PageInfo info = new PdfDocument.PageInfo.Builder(
                        bmp.getWidth(), bmp.getHeight(), i + 1).create();
                PdfDocument.Page pg = doc.startPage(info);
                pg.getCanvas().drawBitmap(bmp, 0, 0, null);
                doc.finishPage(pg);
                bmp.recycle();
            }
            doc.writeTo(os);
        } finally {
            try {
                doc.close();
            } catch (Exception ignored) {
            }
        }
    }

    private void drawAnnotsAt(Canvas canvas, List<Annot> anns, float w, float h) {
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        for (Annot a : anns) {
            if (a.type == Annot.TEXT) {
                if (a.text == null || a.text.isEmpty()) continue;
                paint.reset();
                paint.setAntiAlias(true);
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(a.color);
                paint.setTextSize(a.size * w);
                float[] p0 = a.points.get(0);
                canvas.drawText(a.text, p0[0] * w, p0[1] * h, paint);
            } else {
                paint.reset();
                paint.setAntiAlias(true);
                paint.setStyle(Paint.Style.STROKE);
                paint.setColor(a.color);
                paint.setStrokeWidth(a.width * w);
                paint.setStrokeCap(a.type == Annot.HIGHLIGHT ? Paint.Cap.BUTT : Paint.Cap.ROUND);
                paint.setStrokeJoin(Paint.Join.ROUND);
                if (a.type == Annot.HIGHLIGHT) paint.setAlpha(110);
                Path path = new Path();
                for (int i = 0; i < a.points.size(); i++) {
                    float[] p = a.points.get(i);
                    if (i == 0) path.moveTo(p[0] * w, p[1] * h);
                    else path.lineTo(p[0] * w, p[1] * h);
                }
                canvas.drawPath(path, paint);
            }
        }
    }

    private boolean openRenderer() {
        try {
            pageRenderer = new PageRenderer(this, uri);
            pageCount = pageRenderer.getPageCount();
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
        new KitDialog.Builder(this)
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
                            runOnUiThread(() -> {
                                try {
                                    pageRenderer = new PageRenderer(this,
                                            Uri.fromFile(decryptedFile));
                                    pageRenderer.setRenderWidth(renderW);
                                    pageRenderer.warmAspects();
                                    pageCount = pageRenderer.getPageCount();
                                    adapter = new ViewerAdapter(pageRenderer, renderW);
                                    adapter.setAnnotations(annotations);
                                    adapter.setTapSink(() -> {
                                        if (!editMode) toggleChrome();
                                    });
                                    adapter.setAnnotSink(new ViewerAdapter.AnnotSink() {
                                        @Override
                                        public void onStrokeDone(int page, int type,
                                                                 int color, float width,
                                                                 List<float[]> pts) {
                                            if (type == Annot.TEXT) return;
                                            addAnnot(new Annot(type, color, width, pts), page);
                                        }

                                        @Override
                                        public void onTapAt(int page, float nx, float ny) {
                                            promptForText(page, nx, ny);
                                        }
                                    });
                                    pages.setAdapter(adapter);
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
                new KitDialog.Builder(this)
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
        new KitDialog.Builder(this)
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
                new KitDialog.Builder(this)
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
                getString(R.string.edit_pages),
                getString(R.string.split),
                getString(R.string.compress),
                getString(R.string.watermark),
                getString(R.string.export_images),
                getString(R.string.extract_text),
                getString(R.string.print),
                getString(R.string.share),
                getString(R.string.details)
        };
        new KitDialog.Builder(this)
                .setItems(items, (d, which) -> {
                    if (which == 0) {
                        night = !night;
                        adapter.setNight(night);
                    } else if (which == 1) {
                        openTool(PageEditorActivity.class);
                    } else if (which == 2) {
                        openTool(SplitActivity.class);
                    } else if (which == 3) {
                        openTool(CompressActivity.class);
                    } else if (which == 4) {
                        openTool(WatermarkActivity.class);
                    } else if (which == 5) {
                        openTool(ExportImagesActivity.class);
                    } else if (which == 6) {
                        openTool(ExtractTextActivity.class);
                    } else if (which == 7) {
                        print();
                    } else if (which == 8) {
                        PdfLibrary.sharePdf(this, uri);
                    } else {
                        showDetails();
                    }
                })
                .show();
    }

    private void openTool(Class<?> cls) {
        Intent i = new Intent(this, cls);
        i.setData(uri);
        startActivity(i);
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
                if (decryptedFile != null) sb.append('\n').append(getString(R.string.decrypt_title));
                new KitDialog.Builder(this)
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
                    if (thumbs.getVisibility() == View.VISIBLE) {
                        notifyItemChanged(page);
                    }
                });
            });
        }

        void loadAround(int center) {
            for (int i = center - 2; i <= center + 6; i++) {
                if (i >= 0 && i < pageCount && cache.get(i) == null) load(i);
            }
        }

        void highlight(int page) {
            if (page == current) return;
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
