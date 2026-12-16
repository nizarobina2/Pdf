package com.pdfkit.app.ui;

import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class ViewerAdapter extends RecyclerView.Adapter<ViewerAdapter.VH> {

    public interface AnnotSink {
        void onStrokeDone(int page, int type, int color, float width, List<float[]> pts);

        void onTapAt(int page, float nx, float ny);
    }

    public interface TapSink {
        void onTap();
    }

    private final PageRenderer renderer;
    private final int pageCount;
    private final int pageWidthPx;
    private boolean night;
    private Map<Integer, List<Annot>> annotations;
    private AnnotSink annotSink;
    private TapSink tapSink;
    private boolean drawEnabled;
    private int drawTool = Annot.PEN;
    private int drawColor = 0xFFD1453B;

    public ViewerAdapter(PageRenderer renderer, int pageWidthPx) {
        this.renderer = renderer;
        this.pageCount = renderer.getPageCount();
        this.pageWidthPx = pageWidthPx;
    }

    public void setAnnotations(Map<Integer, List<Annot>> anns) {
        this.annotations = anns;
    }

    public void setAnnotSink(AnnotSink sink) {
        this.annotSink = sink;
    }

    public void setTapSink(TapSink sink) {
        this.tapSink = sink;
    }

    public void setDrawState(boolean on, int tool, int color) {
        this.drawEnabled = on;
        this.drawTool = tool;
        this.drawColor = color;
    }

    public void setNight(boolean night) {
        this.night = night;
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        PageView pv = new PageView(parent.getContext());
        int gap = (int) (parent.getResources().getDisplayMetrics().density * 4);
        RecyclerView.LayoutParams lp = new RecyclerView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(gap, gap, gap, gap);
        pv.setLayoutParams(lp);
        pv.setElevation(parent.getResources().getDisplayMetrics().density * 2);
        return new VH(pv);
    }

    @Override
    public void onBindViewHolder(@NonNull VH h, int position) {
        h.page.setTag(position);
        h.page.setPageIndex(position);
        h.page.setAspect(renderer.aspect(position));
        h.page.setNight(night);
        h.page.setAnnotations(annotations != null ? annotations.get(position) : null);
        h.page.setDrawMode(drawEnabled, drawTool, drawColor,
                drawTool == Annot.HIGHLIGHT ? 0.045f : 0.005f);
        if (tapSink != null) {
            h.page.setTapListener(() -> tapSink.onTap());
        }
        if (annotSink != null) {
            h.page.setDrawCallback(new PageView.DrawCallback() {
                @Override
                public void onStrokeDone(int page, int type, int color, float width,
                                         List<float[]> pts) {
                    annotSink.onStrokeDone(page, type, color, width, pts);
                }

                @Override
                public void onTapAt(int page, float nx, float ny) {
                    annotSink.onTapAt(page, nx, ny);
                }
            });
        }
        android.graphics.Bitmap cached = renderer.peek(position);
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
    public void onBindViewHolder(@NonNull VH h, int position,
                                 @NonNull List<Object> payloads) {
        if (payloads.isEmpty()) {
            super.onBindViewHolder(h, position, payloads);
            return;
        }
        h.page.setAnnotations(annotations != null ? annotations.get(position) : null);
        h.page.setDrawMode(drawEnabled, drawTool, drawColor,
                drawTool == Annot.HIGHLIGHT ? 0.045f : 0.005f);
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
