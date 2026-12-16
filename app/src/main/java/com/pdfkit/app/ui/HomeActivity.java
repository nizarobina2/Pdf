package com.pdfkit.app.ui;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.bottomsheet.BottomSheetDialog;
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
    private View banner;
    private TextView bannerText;
    private TextView headerStats;
    private TextView proLabel;
    private ImageView proIcon;
    private View searchPill;
    private ActivityResultLauncher<String[]> pdfPicker;
    private ActivityResultLauncher<String> readPermission;
    private Runnable pendingPick;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_home);

        adapter = new PdfListAdapter(this);
        RecyclerView list = findViewById(R.id.list);
        list.setLayoutManager(new GridLayoutManager(this, 2));
        list.setAdapter(adapter);

        headerStats = findViewById(R.id.header_stats);
        banner = findViewById(R.id.access_banner);
        bannerText = findViewById(R.id.access_banner_text);
        searchPill = findViewById(R.id.search);
        proLabel = findViewById(R.id.pro_label);
        proIcon = findViewById(R.id.pro_icon);

        refreshProButton();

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

        findViewById(R.id.search_btn).setOnClickListener(v -> {
            boolean show = searchPill.getVisibility() != View.VISIBLE;
            searchPill.setVisibility(show ? View.VISIBLE : View.GONE);
            if (show) {
                search.requestFocus();
            } else {
                search.setText("");
            }
        });

        findViewById(R.id.settings_btn).setOnClickListener(v ->
                startActivity(new Intent(this, SettingsActivity.class)));
        findViewById(R.id.pro_button).setOnClickListener(v ->
                startActivity(new Intent(this, ProActivity.class)));

        findViewById(R.id.access_banner_grant).setOnClickListener(v -> requestAccess());
        findViewById(R.id.access_banner_close).setOnClickListener(v -> {
            Prefs.dismissAccessBanner(this);
            banner.setVisibility(View.GONE);
        });

        findViewById(R.id.chip_open).setOnClickListener(v ->
                pickOne(uri -> openViewer(uri, PdfLibrary.queryName(this, uri))));
        findViewById(R.id.chip_merge).setOnClickListener(v -> openPicker(() -> {
            List<Uri> uris = PdfKitPickBus.take();
            if (uris != null && !uris.isEmpty()) {
                PdfKitPickBus.dispatch(uris);
                startActivity(new Intent(this, MergeActivity.class));
            }
        }));
        findViewById(R.id.chip_images).setOnClickListener(v ->
                startActivity(new Intent(this, ImagesToPdfActivity.class)));
        findViewById(R.id.chip_text).setOnClickListener(v ->
                startActivity(new Intent(this, TextToPdfActivity.class)));
        findViewById(R.id.chip_extract).setOnClickListener(v -> pickOne(uri -> {
            Intent i = new Intent(this, ExtractTextActivity.class);
            i.setData(uri);
            startActivity(i);
        }));

        selectionBar = findViewById(R.id.selection_bar);
        findViewById(R.id.action_merge).setOnClickListener(v -> mergeSelection());
        findViewById(R.id.action_share).setOnClickListener(v -> shareSelection());
        findViewById(R.id.action_delete).setOnClickListener(v -> deleteSelection());
        findViewById(R.id.action_close).setOnClickListener(v -> adapter.clearSelection());

        findViewById(R.id.fab).setOnClickListener(v -> showCreateSheet());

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
        proLabel.setText(pro ? R.string.pro : R.string.go_pro);
        proIcon.setImageResource(pro ? R.drawable.ic_check : R.drawable.ic_star);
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

    private void openToolWithPick(Class<?> cls) {
        pickOne(uri -> {
            Intent i = new Intent(this, cls);
            i.setData(uri);
            startActivity(i);
        });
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
        v.findViewById(R.id.create_merge).setOnClickListener(x -> {
            sheet.dismiss();
            openPicker(() -> {
                List<Uri> uris = PdfKitPickBus.take();
                if (uris != null && !uris.isEmpty()) {
                    PdfKitPickBus.dispatch(uris);
                    startActivity(new Intent(this, MergeActivity.class));
                }
            });
        });
        v.findViewById(R.id.tool_split).setOnClickListener(x -> {
            sheet.dismiss();
            openToolWithPick(SplitActivity.class);
        });
        v.findViewById(R.id.tool_pages).setOnClickListener(x -> {
            sheet.dismiss();
            openToolWithPick(PageEditorActivity.class);
        });
        v.findViewById(R.id.tool_compress).setOnClickListener(x -> {
            sheet.dismiss();
            openToolWithPick(CompressActivity.class);
        });
        v.findViewById(R.id.tool_watermark).setOnClickListener(x -> {
            sheet.dismiss();
            openToolWithPick(WatermarkActivity.class);
        });
        v.findViewById(R.id.tool_export).setOnClickListener(x -> {
            sheet.dismiss();
            openToolWithPick(ExportImagesActivity.class);
        });
        v.findViewById(R.id.tool_extract).setOnClickListener(x -> {
            sheet.dismiss();
            openToolWithPick(ExtractTextActivity.class);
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
        ((TextView) findViewById(R.id.selection_count))
                .setText(getString(R.string.selected_count, count));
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
}
