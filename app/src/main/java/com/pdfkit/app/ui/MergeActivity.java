package com.pdfkit.app.ui;

import android.net.Uri;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.recyclerview.widget.ItemTouchHelper;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.pdfkit.app.PdfKitApp;
import com.pdfkit.app.R;
import com.pdfkit.app.data.PdfLibrary;
import com.pdfkit.app.pdf.PdfOps;
import com.pdfkit.app.util.Prefs;
import com.pdfkit.app.util.Ui;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class MergeActivity extends BaseActivity {

    private final List<Uri> docs = new ArrayList<>();
    private final List<String> names = new ArrayList<>();
    private DocAdapter adapter;
    private ActivityResultLauncher<String[]> picker;
    private MaterialButton mergeBtn;
    private View proNote;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_merge);

        com.google.android.material.appbar.MaterialToolbar toolbar = findViewById(R.id.toolbar);
        setupToolbar(toolbar);
        ((TextView) findViewById(R.id.title)).setText(R.string.merge_pdfs);

        RecyclerView list = findViewById(R.id.docs);
        adapter = new DocAdapter();
        list.setLayoutManager(new LinearLayoutManager(this));
        list.setAdapter(adapter);

        new ItemTouchHelper(new ItemTouchHelper.SimpleCallback(ItemTouchHelper.UP | ItemTouchHelper.DOWN, 0) {
            @Override
            public boolean onMove(@NonNull RecyclerView rv, @NonNull RecyclerView.ViewHolder from,
                                  @NonNull RecyclerView.ViewHolder to) {
                int a = from.getBindingAdapterPosition(), b = to.getBindingAdapterPosition();
                if (a < 0 || b < 0) return false;
                Collections.swap(docs, a, b);
                Collections.swap(names, a, b);
                adapter.notifyItemMoved(a, b);
                return true;
            }

            @Override
            public void onSwiped(@NonNull RecyclerView.ViewHolder vh, int dir) {
            }
        }).attachToRecyclerView(list);

        picker = registerForActivityResult(new ActivityResultContracts.OpenMultipleDocuments(), uris -> {
            if (uris != null) {
                for (Uri u : uris) {
                    if (!docs.contains(u)) {
                        docs.add(u);
                        names.add(PdfLibrary.queryName(this, u));
                    }
                }
                adapter.notifyDataSetChanged();
                updateEmpty();
                enforceLimit();
            }
        });

        findViewById(R.id.add_pdfs).setOnClickListener(v ->
                picker.launch(new String[]{"application/pdf"}));

        proNote = findViewById(R.id.pro_note);
        proNote.setOnClickListener(v -> startActivity(new android.content.Intent(this, ProActivity.class)));
        mergeBtn = findViewById(R.id.merge_btn);
        mergeBtn.setOnClickListener(v -> merge());

        List<Uri> seeded = PdfKitPickBus.take();
        if (seeded != null) {
            for (Uri u : seeded) {
                docs.add(u);
                names.add(PdfLibrary.queryName(this, u));
            }
        }
        adapter.notifyDataSetChanged();
        updateEmpty();
        enforceLimit();
    }

    private void updateEmpty() {
        findViewById(R.id.empty).setVisibility(docs.isEmpty() ? View.VISIBLE : View.GONE);
    }

    private void enforceLimit() {
        boolean pro = Prefs.isPro(this);
        boolean over = docs.size() > 3;
        proNote.setVisibility(!pro && over ? View.VISIBLE : View.GONE);
        mergeBtn.setEnabled(pro || !over);
        mergeBtn.setAlpha(pro || !over ? 1f : 0.5f);
    }

    private void merge() {
        if (docs.size() < 2) {
            Ui.toast(this, getString(R.string.no_files_added));
            return;
        }
        showProgress(getString(R.string.merging));
        List<Uri> copy = new ArrayList<>(docs);
        PdfKitApp.io().execute(() -> {
            try {
                PdfOps.Request req = new com.pdfkit.app.pdf.PdfOps.Request();
                req.dpi = 150;
                req.jpegQuality = 0;
                for (Uri u : copy) {
                    int n = com.pdfkit.app.pdf.PdfOps.pageCount(this, u);
                    for (int i = 0; i < n; i++) {
                        req.pages.add(new com.pdfkit.app.pdf.PageRef(u, i, 0));
                    }
                }
                PdfLibrary.Output out = PdfLibrary.createOutput(this,
                        getString(R.string.merged_name, names.get(0).replaceAll("(?i)\\.pdf$", "")),
                        "application/pdf");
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

    private class DocAdapter extends RecyclerView.Adapter<VH> {

        @NonNull
        @Override
        public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_doc_row, parent, false);
            return new VH(v);
        }

        @Override
        public void onBindViewHolder(@NonNull VH h, int position) {
            h.name.setText(names.get(position));
            PdfKitApp.io().execute(() -> {
                try {
                    int n = com.pdfkit.app.pdf.PdfOps.pageCount(MergeActivity.this, docs.get(position));
                    h.meta.post(() -> h.meta.setText(getString(R.string.pages, n)));
                } catch (Exception e) {
                    h.meta.post(() -> h.meta.setText(""));
                }
            });
            h.remove.setOnClickListener(v -> {
                int pos = h.getBindingAdapterPosition();
                if (pos >= 0 && pos < docs.size()) {
                    docs.remove(pos);
                    names.remove(pos);
                    adapter.notifyItemRemoved(pos);
                    updateEmpty();
                    enforceLimit();
                }
            });
        }

        @Override
        public int getItemCount() {
            return docs.size();
        }
    }

    private static class VH extends RecyclerView.ViewHolder {
        final TextView name;
        final TextView meta;
        final ImageButton remove;
        final ImageButton drag;

        VH(@NonNull View v) {
            super(v);
            name = v.findViewById(R.id.name);
            meta = v.findViewById(R.id.meta);
            remove = v.findViewById(R.id.remove);
            drag = v.findViewById(R.id.drag);
        }
    }
}
