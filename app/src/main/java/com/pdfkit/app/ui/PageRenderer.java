package com.pdfkit.app.ui;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.pdf.PdfRenderer;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.util.LruCache;

import com.pdfkit.app.PdfKitApp;

import java.io.IOException;
import java.util.HashMap;
import java.util.LinkedList;
import java.util.Map;
import java.util.Queue;
import java.util.function.Consumer;

public class PageRenderer {

    public interface Callback {
        void onBitmap(Bitmap bmp);
    }

    private final ParcelFileDescriptor pfd;
    private final PdfRenderer renderer;
    private final LruCache<Integer, Bitmap> cache;
    private final Queue<Integer> queue = new LinkedList<>();
    private final Map<Integer, Callback> pending = new HashMap<>();
    private final Object lock = new Object();
    private volatile boolean closed;
    private volatile int renderWidth;

    public PageRenderer(Context ctx, Uri uri) throws IOException, SecurityException {
        pfd = ctx.getContentResolver().openFileDescriptor(uri, "r");
        if (pfd == null) throw new IOException("cannot open " + uri);
        renderer = new PdfRenderer(pfd);
        long maxBytes = Math.max(24 * 1024 * 1024,
                (long) (Runtime.getRuntime().maxMemory() * 0.25));
        cache = new LruCache<Integer, Bitmap>((int) (maxBytes / 1024)) {
            @Override
            protected int sizeOf(Integer key, Bitmap value) {
                return value.getByteCount() / 1024;
            }
        };
    }

    public int getPageCount() {
        return renderer.getPageCount();
    }

    public float aspect(int page) {
        synchronized (renderer) {
            if (closed || page < 0 || page >= renderer.getPageCount()) return 1.414f;
            PdfRenderer.Page p = null;
            try {
                p = renderer.openPage(page);
                return p.getHeight() / (float) p.getWidth();
            } catch (Exception e) {
                return 1.414f;
            } finally {
                if (p != null) {
                    try {
                        p.close();
                    } catch (Exception ignored) {
                    }
                }
            }
        }
    }

    public void close() {
        closed = true;
        synchronized (lock) {
            pending.clear();
            queue.clear();
        }
        try {
            renderer.close();
        } catch (Exception ignored) {
        }
        try {
            pfd.close();
        } catch (Exception ignored) {
        }
    }

    public Bitmap peek(int page) {
        return cache.get(page);
    }

    public void request(int page, int widthPx, Callback cb) {
        synchronized (lock) {
            Bitmap hit = cache.get(page);
            if (hit != null && !hit.isRecycled()) {
                cb.onBitmap(hit);
                return;
            }
            pending.put(page, cb);
            queue.remove(page);
            queue.add(page);
        }
        PdfKitApp.io().execute(this::drain);
    }

    public void prefetch(int page, int widthPx) {
        synchronized (lock) {
            if (closed || page < 0 || page >= renderer.getPageCount()) return;
            Bitmap hit = cache.get(page);
            if (hit != null && !hit.isRecycled()) return;
            if (pending.containsKey(page)) return;
            pending.put(page, b -> {
            });
            queue.add(page);
        }
        PdfKitApp.io().execute(this::drain);
    }

    private void drain() {
        while (true) {
            int page;
            Callback cb;
            synchronized (lock) {
                if (closed) return;
                Integer next = queue.poll();
                if (next == null) return;
                page = next;
                cb = pending.remove(page);
                if (cb == null) continue;
            }
            try {
                Bitmap bmp = renderPage(page);
                if (bmp != null) {
                    synchronized (lock) {
                        if (closed) {
                            bmp.recycle();
                            return;
                        }
                        cache.put(page, bmp);
                    }
                }
                Bitmap finalBmp = bmp;
                runOnMain(() -> cb.onBitmap(finalBmp));
            } catch (Exception e) {
                runOnMain(() -> cb.onBitmap(null));
            }
        }
    }

    private Bitmap renderPage(int index) throws Exception {
        if (closed) return null;
        PdfRenderer.Page page;
        synchronized (renderer) {
            page = renderer.openPage(index);
        }
        try {
            int srcW = page.getWidth();
            int srcH = page.getHeight();
            int w = renderWidth > 0
                    ? Math.min(2048, Math.max(720, renderWidth))
                    : Math.min(2048, srcW * 2);
            int h = Math.max(1, Math.round(srcH * (w / (float) srcW)));
            Bitmap bmp = Bitmap.createBitmap(w, h, Bitmap.Config.RGB_565);
            bmp.eraseColor(0xFFFFFFFF);
            android.graphics.Matrix m = new android.graphics.Matrix();
            m.setScale(w / (float) srcW, h / (float) srcH);
            page.render(bmp, null, m, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
            return bmp;
        } finally {
            page.close();
        }
    }

    public void setRenderWidth(int px) {
        this.renderWidth = px;
    }

    private void runOnMain(Runnable r) {
        new android.os.Handler(android.os.Looper.getMainLooper()).post(r);
    }
}
