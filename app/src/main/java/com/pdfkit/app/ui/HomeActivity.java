package com.pdfkit.app.ui;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.TextView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.chip.Chip;
import com.pdfkit.app.PdfKitApp;
import com.pdfkit.app.R;
import com.pdfkit.app.data.PdfItem;
import com.pdfkit.app.data.PdfLibrary;
import com.pdfkit.app.util.Prefs;
import com.pdfkit.app.util.Ui;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class HomeActivity extends BaseActivity implements PdfListAdapter.Callbacks {

    private PdfListAdapter adapter;
    private View selectionBar;
    private TextView selectionCount;
    private View banner;
    private ActivityResultLauncher<String[]> pdfPicker;
    private Runnable pendingPick;
    private List<PdfItem> cache = new ArrayList<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_home);

        adapter = new PdfListAdapter(this);
        RecyclerView list = findViewById(R.id.list);
        list.setLayoutManager(new GridLayoutManager(this, 2));
        list.setAdapter(adapter);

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

        ImageButton searchBtn = findViewById(R.id.search_btn);
        ImageButton settingsBtn = findViewById(R.id.settings_btn);
        searchBtn.setOnClickListener(v -> {
            View s = findViewById(R.id.search_bar);
            if (s.getVisibility() == View.VISIBLE) {
                s.setVisibility(View.GONE);
                search.setText("");
            } else {
                s.setVisibility(View.VISIBLE);
                search.requestFocus();
            }
        });
        settingsBtn.setOnClickListener(v ->
                startActivity(new Intent(this, SettingsActivity.class)));

        banner = findViewById(R.id.access_banner);
        TextView bannerText = findViewById(R.id.access_banner_text);
        bannerText.setText(getString(R.string.grant_access_msg));
        findViewById(R.id.access_banner_grant).setOnClickListener(v -> requestAllFiles());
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
                List<Uri> copy = new ArrayList<>(uris);
                Runnable run = pendingPick;
                pendingPick = null;
                PdfKitPickBus.dispatch(copy);
                run.run();
            }
            pendingPick = null;
        });

        handleViewIntent(getIntent());
        refresh();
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
    protected void onResume() {
        super.onResume();
        refresh();
    }

    private void refresh() {
        PdfKitApp.io().execute(() -> {
            List<PdfItem> items = PdfLibrary.queryPdfs(this);
            runOnUiThread(() -> {
                cache = items;
                adapter.submit(items);
                findViewById(R.id.empty_state).setVisibility(
                        items.isEmpty() ? View.VISIBLE : View.GONE);
                boolean access = android.os.Build.VERSION.SDK_INT < 30
                        || android.os.Environment.isExternalStorageManager();
                banner.setVisibility(!access && !Prefs.accessBannerDismissed(this)
                        ? View.VISIBLE : View.GONE);
            });
        });
    }

    private void requestAllFiles() {
        if (android.os.Build.VERSION.SDK_INT < 30) {
            Ui.toast(this, getString(R.string.grant_access_title));
            return;
        }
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
    }

    private void bindTools() {
        findViewById(R.id.tool_merge).setOnClickListener(v -> openPicker(() ->
                startActivity(new Intent(this, MergeActivity.class))));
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
        findViewById(R.id.tool_export).setOnClickListener(v -> pickOne(uri -> {
            Intent i = new Intent(this, ExportImagesActivity.class);
            i.setData(uri);
            startActivity(i);
        }));
    }

    private interface UriConsumer {
        void accept(Uri uri);
    }

    private void pickOne(UriConsumer consumer) {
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
        Ui.confirm(this, getString(R.string.blank_pdf), getString(R.string.blank_name, ""),
                () -> PdfKitApp.io().execute(() -> {
                    try {
                        com.pdfkit.app.pdf.PdfOps.Request req = new com.pdfkit.app.pdf.PdfOps.Request();
                        String name = getString(R.string.blank_name,
                                new java.text.SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US)
                                        .format(new java.util.Date()));
                        PdfLibrary.Output out = PdfLibrary.createOutput(this, name, "application/pdf");
                        com.pdfkit.app.pdf.PdfOps.createBlank(out.stream, 595, 842, 1);
                        Uri saved = PdfLibrary.finishOutput(this, out);
                        runOnUiThread(() -> Ui.toast(this, getString(R.string.done_message)));
                        if (saved != null) refresh();
                    } catch (Exception e) {
                        runOnUiThread(() -> Ui.error(this, e));
                    }
                }));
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
                runOnUiThread(() -> {
                    adapter.clearSelection();
                    refresh();
                });
            });
        });
    }
}
