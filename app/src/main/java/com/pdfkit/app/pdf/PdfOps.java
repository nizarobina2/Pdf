package com.pdfkit.app.pdf;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.pdf.PdfDocument;
import android.graphics.pdf.PdfRenderer;
import android.net.Uri;
import android.os.ParcelFileDescriptor;

import java.io.OutputStream;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class PdfOps {

    public static final int QUALITY_HIGH = 92;
    public static final int QUALITY_MEDIUM = 70;
    public static final int QUALITY_LOW = 45;

    public static class Request {
        public final List<PageRef> pages = new ArrayList<>();
        public int dpi = 150;
        public int jpegQuality = QUALITY_MEDIUM;
        public String watermarkText;
        public int watermarkAlpha = 38;
        public float watermarkAngle = 30f;
        public boolean watermarkTiled = false;
        public float watermarkSize = 42f;
    }

    public static int pageCount(Context ctx, Uri uri) throws Exception {
        try (ParcelFileDescriptor pfd = ctx.getContentResolver().openFileDescriptor(uri, "r")) {
            PdfRenderer renderer = new PdfRenderer(pfd);
            int n = renderer.getPageCount();
            renderer.close();
            return n;
        }
    }

    public static List<android.graphics.PointF> pageSizes(Context ctx, Uri uri) throws Exception {
        List<android.graphics.PointF> out = new ArrayList<>();
        try (ParcelFileDescriptor pfd = ctx.getContentResolver().openFileDescriptor(uri, "r")) {
            PdfRenderer renderer = new PdfRenderer(pfd);
            int pw0, ph0;
            for (int i = 0; i < renderer.getPageCount(); i++) {
                PdfRenderer.Page page = renderer.openPage(i);
                pw0 = page.getWidth(); ph0 = page.getHeight();
                out.add(new android.graphics.PointF(pw0, ph0));
                page.close();
            }
            renderer.close();
        }
        return out;
    }

    public static int renderMode() {
        return android.os.Build.VERSION.SDK_INT >= 22
                ? PdfRenderer.Page.RENDER_MODE_FOR_PRINT
                : PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY;
    }

    public static void transform(Context ctx, Request req, OutputStream out) throws Exception {
        if (req.pages.isEmpty()) throw new IllegalArgumentException("no pages");

        Map<Uri, PdfRenderer> renderers = new LinkedHashMap<>();
        PdfDocument doc = new PdfDocument();
        try {
            for (PageRef ref : req.pages) {
                PdfRenderer renderer = renderers.get(ref.uri);
                if (renderer == null) {
                    ParcelFileDescriptor pfd = ctx.getContentResolver().openFileDescriptor(ref.uri, "r");
                    if (pfd == null) throw new java.io.IOException("cannot open " + ref.uri);
                    renderer = new PdfRenderer(pfd);
                    renderers.put(ref.uri, renderer);
                }
            }

            int pageNo = 1;
            for (PageRef ref : req.pages) {
                PdfRenderer renderer = renderers.get(ref.uri);
                PdfRenderer.Page page = renderer.openPage(ref.pageIndex);
                int pw0 = page.getWidth();
                int ph0 = page.getHeight();
                float scale = req.dpi / 72f;
                int bw = Math.max(1, Math.round(pw0 * scale));
                int bh = Math.max(1, Math.round(ph0 * scale));

                Bitmap src = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888);
                src.eraseColor(0xFFFFFFFF);
                Matrix fit = new Matrix();
                fit.setScale(scale, scale);
                page.render(src, null, fit, renderMode());
                page.close();

                if (req.jpegQuality > 0) {
                    java.io.ByteArrayOutputStream bos = new java.io.ByteArrayOutputStream();
                    src.compress(Bitmap.CompressFormat.JPEG, req.jpegQuality, bos);
                    byte[] data = bos.toByteArray();
                    Bitmap re = android.graphics.BitmapFactory.decodeByteArray(data, 0, data.length);
                    if (re != null && re != src) {
                        src.recycle();
                        src = re;
                    }
                }

                boolean swap = (ref.rotation == 90 || ref.rotation == 270);
                int pw = swap ? ph0 : pw0;
                int ph = swap ? pw0 : ph0;

                Bitmap draw = src;
                if (ref.rotation != 0) {
                    Matrix rot = new Matrix();
                    rot.postRotate(ref.rotation);
                    draw = Bitmap.createBitmap(src, 0, 0, src.getWidth(), src.getHeight(), rot, true);
                }

                PdfDocument.Page outPage = doc.startPage(
                        new PdfDocument.PageInfo.Builder(pw, ph, pageNo++).create());
                Canvas canvas = outPage.getCanvas();
                canvas.drawBitmap(draw, (pw - draw.getWidth()) / 2f, (ph - draw.getHeight()) / 2f, null);
                if (req.watermarkText != null && !req.watermarkText.trim().isEmpty()) {
                    drawWatermark(canvas, pw, ph, req);
                }
                doc.finishPage(outPage);

                if (draw != src) draw.recycle();
                src.recycle();
            }

            doc.writeTo(out);
        } finally {
            for (PdfRenderer r : renderers.values()) {
                try {
                    r.close();
                } catch (Exception ignored) {
                }
            }
            doc.close();
        }
    }

    public static void drawWatermarkPreview(Bitmap bmp, String text, int alpha, float size,
                                            float angle, boolean tiled) {
        Request r = new Request();
        r.watermarkText = text;
        r.watermarkAlpha = alpha;
        r.watermarkSize = size;
        r.watermarkAngle = angle;
        r.watermarkTiled = tiled;
        drawWatermark(new Canvas(bmp), bmp.getWidth(), bmp.getHeight(), r);
    }

    private static void drawWatermark(Canvas canvas, int w, int h, Request req) {
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setColor(0xFF1A1D21);
        paint.setAlpha(req.watermarkAlpha);
        paint.setTextSize(req.watermarkSize);
        paint.setFakeBoldText(true);

        String text = req.watermarkText;
        float textW = paint.measureText(text);
        float pad = Math.max(textW, req.watermarkSize * 6f) * 1.6f;

        canvas.save();
        canvas.rotate(req.watermarkAngle, w / 2f, h / 2f);
        if (req.watermarkTiled) {
            float y = -h;
            int row = 0;
            while (y < h * 2) {
                float x = (row++ % 2 == 0) ? -pad / 2f : 0;
                while (x < w * 2) {
                    canvas.drawText(text, x, y, paint);
                    x += pad;
                }
                y += req.watermarkSize * 4.5f;
            }
        } else {
            canvas.drawText(text, w / 2f - textW / 2f, h / 2f, paint);
        }
        canvas.restore();
    }

    public static void createBlank(OutputStream out, int widthPt, int heightPt, int pages) throws Exception {
        PdfDocument doc = new PdfDocument();
        try {
            for (int i = 1; i <= pages; i++) {
                PdfDocument.Page page = doc.startPage(
                        new PdfDocument.PageInfo.Builder(widthPt, heightPt, i).create());
                page.getCanvas().drawColor(0xFFFFFFFF);
                doc.finishPage(page);
            }
            doc.writeTo(out);
        } finally {
            doc.close();
        }
    }

    public static Bitmap renderPage(Context ctx, Uri uri, int index, int targetWidthPx) throws Exception {
        try (ParcelFileDescriptor pfd = ctx.getContentResolver().openFileDescriptor(uri, "r")) {
            PdfRenderer renderer = new PdfRenderer(pfd);
            Bitmap bmp = null;
            if (index < renderer.getPageCount()) {
                PdfRenderer.Page page = renderer.openPage(index);
                int srcW = page.getWidth();
                int srcH = page.getHeight();
                int w = targetWidthPx;
                int h = Math.max(1, Math.round(srcH * (w / (float) srcW)));
                bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
                bmp.eraseColor(0xFFFFFFFF);
                Matrix m = new Matrix();
                m.setScale(w / (float) srcW, h / (float) srcH);
                page.render(bmp, null, m, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
                page.close();
            }
            renderer.close();
            return bmp;
        }
    }
}
