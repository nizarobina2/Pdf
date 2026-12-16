package com.pdfkit.app.ui;

import android.graphics.Bitmap;
import android.graphics.Matrix;
import android.net.Uri;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.ItemTouchHelper;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButton;
import com.pdfkit.app.PdfKitApp;
import com.pdfkit.app.R;
import com.pdfkit.app.data.PdfLibrary;
import com.pdfkit.app.util.Ui;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class PageEditorActivity extends BaseActivity {

    private Uri uri;
    private int pageCount;
    private final List<Integer> order = new ArrayList<>();
    private final List<Integer> rotations = new ArrayList<>();
    private final List<Boolean> deleted = new ArrayList<>();
    private PageThumbAdapter adapter;
    private MaterialButton saveBtn;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_page_editor);

        com.google.android.material.appbar.MaterialToolbar toolbar = findViewById(R.id.toolbar);
        setupToolbar(toolbar);
        ((TextView) findViewById(R.id.title)).setText(R.string.edit_pages);

        uri = getIntent().getData();
        if (uri == null) {
            finish();
            return;
        }

        RecyclerView grid = findViewById(R.id.grid);
        grid.setLayoutManager(new GridLayoutManager(this, 3));
        adapter = new PageThumbAdapter();
        grid.setAdapter(adapter);

        new ItemTouchHelper(new ItemTouchHelper.SimpleCallback(
                ItemTouchHelper.UP | ItemTouchHelper.DOWN | ItemTouchHelper.LEFT | ItemTouchHelper.RIGHT, 0) {
            @Override
            public boolean onMove(@NonNull RecyclerView rv, @NonNull RecyclerView.ViewHolder from,
                                  @NonNull RecyclerView.ViewHolder to) {
                int a = from.getBindingAdapterPosition(), b = to.getBindingAdapterPosition();
                if (a < 0 || b < 0) return false;
                List<Integer> visible = visibleIndices();
                if (a >= visible.size() || b >= visible.size()) return false;
                int pa = visible.get(a), pb = visible.get(b);
                Collections.swap(order, order.indexOf(pa), order.indexOf(pb));
                adapter.notifyDataSetChanged();
                return true;
            }

            @Override
            public void onSwiped(@NonNull RecyclerView.ViewHolder vh, int dir) {
            }
        }).attachToRecyclerView(grid);

        saveBtn = findViewById(R.id.save_btn);
        saveBtn.setOnClickListener(v -> save());

        showProgress(getString(R.string.rendering));
        PdfKitApp.io().execute(() -> {
            try {
                pageCount = com.pdfkit.app.pdf.PdfOps.pageCount(this, uri);
                for (int i = 0; i < pageCount; i++) {
                    order.add(i);
                    rotations.add(0);
                    deleted.add(false);
                }
                runOnUiThread(() -> {
                    hideProgress();
                    adapter.notifyDataSetChanged();
                });
            } catch (Exception e) {
                runOnUiThread(() -> {
                    hideProgress();
                    Ui.toast(this, getString(R.string.open_file_failed));
                    finish();
                });
            }
        });
    }

    private List<Integer> visibleIndices() {
        List<Integer> out = new ArrayList<>();
        for (int i = 0; i < order.size(); i++) {
            if (!deleted.get(order.get(i))) out.add(order.get(i));
        }
        return out;
    }

    private void save() {
        List<Integer> visible = visibleIndices();
        if (visible.isEmpty()) {
            Ui.toast(this, getString(R.string.empty_selection));
            return;
        }
        boolean changed = visible.size() != pageCount;
        for (int p : visible) {
            if (rotations.get(p) != 0) changed = true;
        }
        List<Integer> orig = new ArrayList<>();
        for (int i = 0; i < pageCount; i++) orig.add(i);
        if (!changed && orig.equals(order)) {
            Ui.toast(this, getString(R.string.done));
            finish();
            return;
        }
        showProgress(getString(R.string.saving));
        com.pdfkit.app.pdf.PdfOps.Request req = new com.pdfkit.app.pdf.PdfOps.Request();
        req.dpi = 150;
        req.jpegQuality = 0;
        for (int p : visible) {
            req.pages.add(new com.pdfkit.app.pdf.PageRef(uri, p, rotations.get(p)));
        }
        String base = PdfLibrary.queryName(this, uri).replaceAll("(?i)\\.pdf$", "");
        PdfKitApp.io().execute(() -> {
            try {
                PdfLibrary.Output out = PdfLibrary.createOutput(this,
                        getString(R.string.edited_name, base), "application/pdf");
                com.pdfkit.app.pdf.PdfOps.transform(this, req, out.stream);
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

    private class PageThumbAdapter extends RecyclerView.Adapter<VH> {

        @NonNull
        @Override
        public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View v = LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.item_page_thumb, parent, false);
            return new VH(v);
        }

        @Override
        public void onBindViewHolder(@NonNull VH h, int position) {
            List<Integer> visible = visibleIndices();
            if (position >= visible.size()) return;
            int page = visible.get(position);
            h.root.setTag(page);
            h.number.setText(String.valueOf(position + 1));
            h.image.setImageDrawable(null);
            h.image.setRotation(0);
            h.root.setAlpha(deleted.get(page) ? 0.3f : 1f);
            int rot = rotations.get(page);
            PdfKitApp.io().execute(() -> {
                Bitmap bmp = null;
                try {
                    bmp = com.pdfkit.app.pdf.PdfOps.renderPage(PageEditorActivity.this, uri, page, 300);
                } catch (Exception ignored) {
                }
                Bitmap f = bmp;
                h.image.post(() -> {
                    if (f != null && h.root.getTag() != null && ((Integer) h.root.getTag()) == page) {
                        h.image.setImageBitmap(f);
                        h.image.setRotation(rot);
                    }
                });
            });
            h.rotateBtn.setOnClickListener(v -> {
                int r = (rotations.get(page) + 90) % 360;
                rotations.set(page, r);
                h.image.animate().rotation(r).setDuration(150).start();
            });
            h.root.setOnClickListener(v -> {
                deleted.set(page, !deleted.get(page));
                h.root.setAlpha(deleted.get(page) ? 0.3f : 1f);
            });
        }

        @Override
        public int getItemCount() {
            return visibleIndices().size();
        }
    }

    private static class VH extends RecyclerView.ViewHolder {
        final View root;
        final ImageView image;
        final TextView number;
        final ImageView rotateBtn;
        final ImageView dragBtn;

        VH(@NonNull View v) {
            super(v);
            root = v;
            image = v.findViewById(R.id.thumb);
            number = v.findViewById(R.id.number);
            rotateBtn = v.findViewById(R.id.rotate_btn);
            dragBtn = v.findViewById(R.id.drag_btn);
        }
    }
}
