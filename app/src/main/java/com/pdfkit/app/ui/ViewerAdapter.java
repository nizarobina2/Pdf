package com.pdfkit.app.ui;

import android.graphics.Bitmap;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.pdfkit.app.R;

public class ViewerAdapter extends RecyclerView.Adapter<ViewerAdapter.VH> {

    private final PageRenderer renderer;
    private final int pageCount;
    private final int pageWidthPx;
    private boolean night;

    public ViewerAdapter(PageRenderer renderer, int pageWidthPx) {
        this.renderer = renderer;
        this.pageCount = renderer.getPageCount();
        this.pageWidthPx = pageWidthPx;
    }

    public void setNight(boolean night) {
        this.night = night;
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        PageView pv = new PageView(parent.getContext());
        int pad = (int) (parent.getResources().getDisplayMetrics().density * 8);
        RecyclerView.LayoutParams lp = new RecyclerView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(pad, pad, pad, pad);
        pv.setLayoutParams(lp);
        return new VH(pv);
    }

    @Override
    public void onBindViewHolder(@NonNull VH h, int position) {
        h.page.setTag(position);
        h.page.setNight(night);
        Bitmap cached = renderer.peek(position);
        if (cached != null && !cached.isRecycled()) {
            h.page.setBitmap(cached);
            return;
        }
        h.page.clear();
        renderer.request(position, pageWidthPx, bmp -> {
            if (bmp != null && h.page.getTag() != null
                    && ((Integer) h.page.getTag()) == position) {
                h.page.setBitmap(bmp);
            }
        });
    }

    @Override
    public int getItemCount() {
        return pageCount;
    }

    static class VH extends RecyclerView.ViewHolder {
        final PageView page;

        VH(@NonNull View itemView) {
            super(itemView);
            page = (PageView) itemView;
        }
    }
}
