package com.pdfkit.app.ui;

import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.pdfkit.app.PdfKitApp;
import com.pdfkit.app.R;
import com.pdfkit.app.data.PdfItem;
import com.pdfkit.app.data.PdfLibrary;
import com.pdfkit.app.util.Ui;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class PdfListAdapter extends RecyclerView.Adapter<PdfListAdapter.VH> {

    public interface Callbacks {
        void onOpen(PdfItem item);

        void onSelectionChanged(int count);
    }

    private final List<PdfItem> all = new ArrayList<>();
    private final List<PdfItem> shown = new ArrayList<>();
    private final android.util.LruCache<String, android.graphics.Bitmap> thumbCache =
            new android.util.LruCache<String, android.graphics.Bitmap>(48) {
                protected int sizeOf(String k, android.graphics.Bitmap v) {
                    return v.getByteCount() / 1024;
                }
            };
    private final Callbacks callbacks;
    private boolean selectionMode;
    private String query = "";

    public PdfListAdapter(Callbacks callbacks) {
        this.callbacks = callbacks;
    }

    public void submit(List<PdfItem> items) {
        all.clear();
        all.addAll(items);
        refilter();
    }

    public void setQuery(String q) {
        query = q == null ? "" : q;
        refilter();
    }

    private void refilter() {
        shown.clear();
        String q = query.toLowerCase(Locale.ROOT);
        for (PdfItem it : all) {
            if (q.isEmpty() || it.name.toLowerCase(Locale.ROOT).contains(q)) shown.add(it);
        }
        notifyDataSetChanged();
    }

    public List<PdfItem> getSelected() {
        List<PdfItem> out = new ArrayList<>();
        for (PdfItem it : shown) if (it.selected) out.add(it);
        return out;
    }

    public List<PdfItem> getShown() {
        return shown;
    }

    public void clearSelection() {
        for (PdfItem it : shown) it.selected = false;
        selectionMode = false;
        notifyDataSetChanged();
        callbacks.onSelectionChanged(0);
    }

    public boolean isSelectionMode() {
        return selectionMode;
    }

    @NonNull
    @Override
    public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_pdf, parent, false);
        return new VH(v);
    }

    @Override
    public void onBindViewHolder(@NonNull VH h, int position) {
        PdfItem item = shown.get(position);
        h.title.setText(item.name);
        h.meta.setText(Ui.formatSize(item.size) + "  ·  " + SimpleDateFormat.getDateInstance(
                SimpleDateFormat.MEDIUM, Locale.getDefault()).format(new Date(item.modified * 1000L)));
        h.check.setVisibility(selectionMode ? View.VISIBLE : View.GONE);
        h.check.setOnCheckedChangeListener(null);
        h.check.setChecked(item.selected);
        h.check.setOnCheckedChangeListener((b, c) -> {
            item.selected = c;
            callbacks.onSelectionChanged(getSelected().size());
        });
        android.graphics.Bitmap cached = thumbCache.get(item.uri.toString());
        if (cached != null && !cached.isRecycled()) {
            h.thumb.setImageBitmap(cached);
            h.thumb.setColorFilter(null);
        } else {
            h.thumb.setScaleType(ImageView.ScaleType.FIT_CENTER);
            h.thumb.setImageResource(R.drawable.ic_file_pdf);
            h.thumb.setColorFilter(0x33000000);
            PdfKitApp.io().execute(() -> {
                BitmapThumb bmp = load(item);
                h.thumb.post(() -> {
                    if (bmp.bitmap != null) {
                        thumbCache.put(item.uri.toString(), bmp.bitmap);
                        if (h.thumb.getTag() == item.uri) {
                            h.thumb.setImageBitmap(bmp.bitmap);
                            h.thumb.setColorFilter(null);
                        }
                    }
                });
            });
            h.thumb.setTag(item.uri);
        }
        h.itemView.setActivated(item.selected);
        h.itemView.setOnClickListener(v -> {
            if (selectionMode) {
                h.check.setChecked(!item.selected);
            } else {
                callbacks.onOpen(item);
            }
        });
        h.itemView.setOnLongClickListener(v -> {
            if (!selectionMode) {
                selectionMode = true;
                h.check.setChecked(true);
                callbacks.onSelectionChanged(getSelected().size());
                notifyDataSetChanged();
                return true;
            }
            return false;
        });
    }

    private static class BitmapThumb {
        android.graphics.Bitmap bitmap;
    }

    private BitmapThumb load(PdfItem item) {
        BitmapThumb t = new BitmapThumb();
        t.bitmap = PdfLibrary.getThumbnail(PdfKitApp.get(), item.uri);
        return t;
    }

    @Override
    public int getItemCount() {
        return shown.size();
    }

    static class VH extends RecyclerView.ViewHolder {
        final ImageView thumb;
        final TextView title;
        final TextView meta;
        final CheckBox check;

        VH(@NonNull View v) {
            super(v);
            thumb = v.findViewById(R.id.thumb);
            title = v.findViewById(R.id.title);
            meta = v.findViewById(R.id.meta);
            check = v.findViewById(R.id.check);
        }
    }
}
