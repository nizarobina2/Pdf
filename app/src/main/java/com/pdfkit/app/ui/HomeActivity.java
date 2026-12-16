package com.pdfkit.app.ui;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.pdfkit.app.PdfKitApp;
import com.pdfkit.app.R;
import com.pdfkit.app.data.PdfItem;
import com.pdfkit.app.data.PdfLibrary;
import com.pdfkit.app.util.Prefs;
import com.pdfkit.app.util.Ui;

import java.util.ArrayList;
import java.util.List;

public class HomeActivity extends BaseActivity implements PdfListAdapter.Callbacks {

    private PdfListAdapter adapter;
    private View selectionBar;
    private TextView selectionCount;
    private View banner;
    private TextView bannerText;
    private TextView headerStats;
    private MaterialButton proButton;
    private View recentsSection;
    private RecentAdapter recentAdapter;
    private ActivityResultLauncher<String[]> pdfPicker;
    private ActivityResultLauncher<String> readPermission;
    private Runnable pendingPick;
    private List<String[]> recents = new ArrayList<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_home);

        adapter = new PdfListAdapter(this);
        RecyclerView list = findViewById(R.id.list);
        list.setLayoutManager(new GridLayoutManager(this, 2));
        list.setAdapter(adapter);

        headerStats = findViewById(R.id.header_stats);
        proButton = findViewById(R.id.pro_button);
        banner = findViewById(R.id.access_banner);
        bannerText = findViewById(R.id.access_banner_text);

        refreshProButton();

        recentAdapter = new RecentAdapter();
        RecyclerView recents = findViewById(R.id.recents);
        recents.setLayoutManager(new LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false));
        recents.setAdapter(recentAdapter);
        recentsSection = findViewById(R.id.recents_section);

        EditText search = findViewById(R.id.search);
        search.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {
            }

            public void onTextChanged(CharSequence s, int a, int b, int c) {
            }

            public void afterTextChanged(Editable s) {
                adapter.setQuery(s.toString());
            }
        });

        findViewById(R.id.settings_btn).setOnClickListener(v ->
                startActivity(new Intent(this, SettingsActivity.class)));
        proButton.setOnClickListener(v ->
                startActivity(new Intent(this, ProActivity.class)));

        findViewById(R.id.access_banner_grant).setOnClickListener(v -> requestAccess());
        findViewById(R.id.access_banner_close).setOnClickListener(v -> {
            Prefs.dismissAccessBanner(this);
            banner.setVisibility(View.GONE);
        });

        selectionBar = findViewById(R.id.selection_bar);
        selectionCount = findViewById(R.id.selection_count);
        findViewById(R.id.action_merge).setOnClickListener(v -> mergeSelection());
        findViewById(R.id.action_share).setOnClickListener(v -> shareSelection());
        findViewById(R.id.action_delete).setOnClickListener(v -> deleteSelection());
        findViewById(R.id.action_close).setOnClickListener(v -> adapter.clearSelection());

        findViewById(R.id.fab).setOnClickListener(v -> showCreateSheet());

        bindTools();

        pdfPicker = registerForActivityResult(new ActivityResultContracts.OpenMultipleDocuments(), uris -> {
            if (pendingPick != null && uris != null && !uris.isEmpty()) {
                PdfKitPickBus.dispatch(new ArrayList<>(uris));
                Runnable run = pendingPick;
                pendingPick = null;
                run.run();
            }
            pendingPick = null;
        });

        readPermission = registerForActivityResult(
                new ActivityResultContracts.RequestPermission(), granted -> refresh());

        handleViewIntent(getIntent());
        refresh();
    }

    private void refreshProButton() {
        boolean pro = Prefs.isPro(this);
        proButton.setText(pro ? R.string.pro : R.string.go_pro);
        proButton.setIconResource(pro ? R.drawable.ic_check : R.drawable.ic_star);
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshProButton();
        refresh();
    }

    private void refresh() {
        PdfKitApp.io().execute(() -> {
            final List<PdfItem> items = PdfLibrary.queryPdfs(this);
            final List<String[]> rec = Prefs.getRecents(this);
            long total = 0;
            for (PdfItem it : items) total += it.size;
            final long totalBytes = total;
            runOnUiThread(() -> {
                adapter.submit(items);
                findViewById(R.id.empty_state).setVisibility(
                        items.isEmpty() ? View.VISIBLE : View.GONE);
                headerStats.setText(items.isEmpty()
                        ? getString(R.string.docs_count, 0)
                        : getString(R.string.docs_count_size, items.size(), Ui.formatSize(totalBytes)));
                recents = rec;
                recentsSection.setVisibility(rec.isEmpty() ? View.GONE : View.VISIBLE);
                recentAdapter.notifyDataSetChanged();
                updateAccessBanner(items);
            });
        });
    }

    private void updateAccessBanner(List<PdfItem> items) {
        boolean needed;
        if (Build.VERSION.SDK_INT >= 30) {
            needed = !android.os.Environment.isExternalStorageManager();
        } else if (Build.VERSION.SDK_INT >= 23) {
            needed = ContextCompat.checkSelfPermission(this, Manifest.permission.READ_EXTERNAL_STORAGE)
                    != PackageManager.PERMISSION_GRANTED;
        } else {
            needed = false;
        }
        needed = needed && !Prefs.accessBannerDismissed(this);
        if (needed) {
            bannerText.setText(getString(R.string.grant_access_msg));
            banner.setVisibility(View.VISIBLE);
        } else {
            banner.setVisibility(View.GONE);
        }
    }

    private void requestAccess() {
        if (Build.VERSION.SDK_INT >= 30) {
            try {
                Intent i = new Intent(android.provider.Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                        Uri.parse("package:" + getPackageName()));
                startActivity(i);
            } catch (Exception e) {
                try {
                    startActivity(new Intent(android.provider.Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION));
                } catch (Exception ignored) {
                    Ui.toast(this, getString(R.string.generic_error));
                }
            }
        } else if (Build.VERSION.SDK_INT >= 23) {
            readPermission.launch(Manifest.permission.READ_EXTERNAL_STORAGE);
        }
    }

    private void bindTools() {
        findViewById(R.id.tool_merge).setOnClickListener(v -> openPicker(() -> {
            List<Uri> uris = PdfKitPickBus.take();
            if (uris != null && !uris.isEmpty()) {
                PdfKitPickBus.dispatch(uris);
                startActivity(new Intent(this, MergeActivity.class));
            }
        }));
        findViewById(R.id.tool_split).setOnClickListener(v -> pickOne(uri -> {
            Intent i = new Intent(this, SplitActivity.class);
            i.setData(uri);
            startActivity(i);
        }));
        findViewById(R.id.tool_pages).setOnClickListener(v -> pickOne(uri -> {
            Intent i = new Intent(this, PageEditorActivity.class);
            i.setData(uri);
            startActivity(i);
        }));
        findViewById(R.id.tool_compress).setOnClickListener(v -> pickOne(uri -> {
            Intent i = new Intent(this, CompressActivity.class);
            i.setData(uri);
            startActivity(i);
        }));
        findViewById(R.id.tool_watermark).setOnClickListener(v -> pickOne(uri -> {
            Intent i = new Intent(this, WatermarkActivity.class);
            i.setData(uri);
            startActivity(i);
        }));
        findViewById(R.id.tool_text).setOnClickListener(v -> pickOne(uri -> {
            Intent i = new Intent(this, ExtractTextActivity.class);
            i.setData(uri);
            startActivity(i);
        }));
        findViewById(R.id.tool_export).setOnClickListener(v -> pickOne(uri -> {
            Intent i = new Intent(this, ExportImagesActivity.class);
            i.setData(uri);
            startActivity(i);
        }));
        findViewById(R.id.tool_open).setOnClickListener(v -> pickOne(uri ->
                openViewer(uri, PdfLibrary.queryName(this, uri))));
    }

    private void pickOne(java.util.function.Consumer<Uri> consumer) {
        pendingPick = () -> {
            List<Uri> uris = PdfKitPickBus.take();
            if (uris != null && !uris.isEmpty()) {
                consumer.accept(uris.get(0));
            }
        };
        pdfPicker.launch(new String[]{"application/pdf"});
    }

    private void openPicker(Runnable onNext) {
        pendingPick = onNext;
        pdfPicker.launch(new String[]{"application/pdf"});
    }

    private void showCreateSheet() {
        BottomSheetDialog sheet = new BottomSheetDialog(this);
        View v = getLayoutInflater().inflate(R.layout.sheet_create, null);
        sheet.setContentView(v);
        v.findViewById(R.id.create_images).setOnClickListener(x -> {
            sheet.dismiss();
            startActivity(new Intent(this, ImagesToPdfActivity.class));
        });
        v.findViewById(R.id.create_text).setOnClickListener(x -> {
            sheet.dismiss();
            startActivity(new Intent(this, TextToPdfActivity.class));
        });
        v.findViewById(R.id.create_blank).setOnClickListener(x -> {
            sheet.dismiss();
            createBlankPdf();
        });
        sheet.show();
    }

    private void createBlankPdf() {
        PdfKitApp.io().execute(() -> {
            try {
                String name = getString(R.string.blank_name,
                        new java.text.SimpleDateFormat("yyyyMMdd_HHmmss", java.util.Locale.US)
                                .format(new java.util.Date()));
                PdfLibrary.Output out = PdfLibrary.createOutput(this, name, "application/pdf");
                com.pdfkit.app.pdf.PdfOps.createBlank(out.stream, 595, 842, 1);
                PdfLibrary.finishOutput(this, out);
                runOnUiThread(() -> {
                    Ui.toast(this, getString(R.string.done_message));
                    refresh();
                });
            } catch (Exception e) {
                runOnUiThread(() -> Ui.error(this, e));
            }
        });
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleViewIntent(intent);
    }

    private void handleViewIntent(Intent intent) {
        if (intent != null && Intent.ACTION_VIEW.equals(intent.getAction()) && intent.getData() != null) {
            openViewer(intent.getData(), PdfLibrary.queryName(this, intent.getData()));
        }
    }

    @Override
    public void onOpen(PdfItem item) {
        openViewer(item.uri, item.name);
    }

    private void openViewer(Uri uri, String name) {
        Prefs.addRecent(this, uri.toString(), name);
        Intent i = new Intent(this, ViewerActivity.class);
        i.setData(uri);
        i.putExtra("name", name);
        startActivity(i);
    }

    @Override
    public void onSelectionChanged(int count) {
        boolean on = count > 0;
        selectionBar.setVisibility(on ? View.VISIBLE : View.GONE);
        findViewById(R.id.fab).setVisibility(on ? View.GONE : View.VISIBLE);
        selectionCount.setText(getString(R.string.selected_count, count));
        findViewById(R.id.action_merge).setEnabled(count >= 2);
        findViewById(R.id.action_merge).setAlpha(count >= 2 ? 1f : 0.4f);
    }

    private void mergeSelection() {
        List<PdfItem> sel = adapter.getSelected();
        if (sel.size() < 2) return;
        List<Uri> uris = new ArrayList<>();
        for (PdfItem it : sel) uris.add(it.uri);
        PdfKitPickBus.dispatch(uris);
        startActivity(new Intent(this, MergeActivity.class));
        adapter.clearSelection();
    }

    private void shareSelection() {
        List<PdfItem> sel = adapter.getSelected();
        if (sel.size() == 1) {
            PdfLibrary.sharePdf(this, sel.get(0).uri);
        } else {
            ArrayList<Uri> uris = new ArrayList<>();
            for (PdfItem it : sel) uris.add(it.uri);
            PdfLibrary.sharePdfs(this, uris);
        }
        adapter.clearSelection();
    }

    private void deleteSelection() {
        List<PdfItem> sel = adapter.getSelected();
        if (sel.isEmpty()) return;
        String msg = sel.size() == 1
                ? getString(R.string.delete_confirm_msg, sel.get(0).name)
                : getString(R.string.selected_count, sel.size());
        Ui.confirm(this, getString(R.string.delete_confirm_title), msg, () -> {
            PdfKitApp.io().execute(() -> {
                for (PdfItem it : sel) PdfLibrary.delete(this, it.uri);
                runOnUiThread(this::refresh);
            });
        });
    }

    private class RecentAdapter extends RecyclerView.Adapter<RecentVH> {

        @NonNull
        @Override
        public RecentVH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View v = LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.item_recent, parent, false);
            return new RecentVH(v);
        }

        @Override
        public void onBindViewHolder(@NonNull RecentVH h, int position) {
            if (position >= recents.size()) return;
            final String[] entry = recents.get(position);
            String name = entry.length > 1 ? entry[1] : "document.pdf";
            h.name.setText(name);
            h.thumb.setImageDrawable(null);
            h.thumb.setScaleType(ImageView.ScaleType.FIT_CENTER);
            h.thumb.setImageResource(R.drawable.ic_file_pdf);
            h.thumb.setColorFilter(0x33000000);
            final Uri uri = Uri.parse(entry[0]);
            PdfKitApp.io().execute(() -> {
                Bitmap bmp = PdfLibrary.getThumbnail(HomeActivity.this, uri);
                if (bmp != null) {
                    h.thumb.post(() -> {
                        h.thumb.setImageBitmap(bmp);
                        h.thumb.setColorFilter(null);
                    });
                }
            });
            h.itemView.setOnClickListener(v -> openViewer(uri, name));
        }

        @Override
        public int getItemCount() {
            return recents.size();
        }
    }

    private static class RecentVH extends RecyclerView.ViewHolder {
        final ImageView thumb;
        final TextView name;

        RecentVH(@NonNull View v) {
            super(v);
            thumb = v.findViewById(R.id.thumb);
            name = v.findViewById(R.id.name);
        }
    }
}
