package com.pdfkit.app.ui;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.util.AttributeSet;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.OverScroller;

import com.pdfkit.app.R;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class PageView extends FrameLayout {

    public interface TapListener {
        void onSingleTap();
    }

    public interface DrawCallback {
        void onStrokeDone(int page, int type, int color, float width, List<float[]> pts);

        void onTapAt(int page, float nx, float ny);
    }

    private class OverlayView extends View {
        OverlayView(Context c) {
            super(c);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            drawAnnotations(canvas, annotations);
            if (liveStroke != null && liveStroke.size() > 1) {
                Paint p = paintFor(liveType, liveColor, liveWidth);
                canvas.drawPath(buildPath(liveStroke), p);
            }
        }
    }

    final ImageView image;
    private final OverlayView overlay;
    private TapListener tapListener;
    private final Matrix matrix = new Matrix();
    private final Matrix inverse = new Matrix();
    private final float[] values = new float[9];

    private float baseScale = 1f;
    private float scale = 1f;
    private static final float MAX_SCALE = 4f;

    private ScaleGestureDetector scaleDetector;
    private GestureDetector gestureDetector;
    private final OverScroller scroller;

    private int lastX, lastY;
    private float bitmapW, bitmapH;

    private float aspect = 1.414f;

    private List<Annot> annotations = Collections.emptyList();
    private boolean drawMode;
    private int page = -1;
    private DrawCallback drawCallback;
    private int liveType = Annot.PEN;
    private int liveColor = 0xFFD1453B;
    private float liveWidth = 0.005f;
    private List<float[]> liveStroke;
    private int drawColor = 0xFFD1453B;
    private float penWidth = 0.005f;
    private float textSize = 0.04f;
    private float touchDownX, touchDownY;
    private boolean moved;

    public PageView(Context context) {
        this(context, null);
    }

    public PageView(Context context, AttributeSet attrs) {
        super(context, attrs);
        inflate(context, R.layout.view_page, this);
        image = findViewById(R.id.page_image);
        image.setScaleType(ImageView.ScaleType.MATRIX);
        image.setBackgroundColor(0xFFFFFFFF);
        overlay = new OverlayView(context);
        addView(overlay, new LayoutParams(
                LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
        scroller = new OverScroller(context);

        setOutlineProvider(new android.view.ViewOutlineProvider() {
            @Override
            public void getOutline(View view, android.graphics.Outline outline) {
                int r = (int) (getResources().getDisplayMetrics().density * 6);
                outline.setRoundRect(0, 0, getWidth(), getHeight(), r);
                outline.setAlpha(1f);
            }
        });
        setClipToOutline(true);

        scaleDetector = new ScaleGestureDetector(context, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            @Override
            public boolean onScale(ScaleGestureDetector detector) {
                if (bitmapW <= 0) return true;
                float factor = detector.getScaleFactor();
                float target = scale * factor;
                if (target < baseScale * 0.9f && factor < 1f) return true;
                target = Math.min(target, MAX_SCALE);
                float px = detector.getFocusX(), py = detector.getFocusY();
                scale = target;
                matrix.postScale(factor, factor, px, py);
                clamp();
                image.setImageMatrix(matrix);
                overlay.invalidate();
                return true;
            }
        });

        gestureDetector = new GestureDetector(context, new GestureDetector.SimpleOnGestureListener() {
            @Override
            public boolean onSingleTapConfirmed(MotionEvent e) {
                if (scale <= baseScale * 1.01f && tapListener != null) {
                    tapListener.onSingleTap();
                    return true;
                }
                return false;
            }

            @Override
            public boolean onDoubleTap(MotionEvent e) {
                if (bitmapW <= 0) return true;
                if (scale > baseScale * 1.05f) {
                    resetZoom(true);
                } else {
                    float target = baseScale * 2.5f;
                    float f = target / scale;
                    matrix.postScale(f, f, e.getX(), e.getY());
                    scale = target;
                    clamp();
                    image.setImageMatrix(matrix);
                }
                overlay.invalidate();
                return true;
            }

            @Override
            public boolean onScroll(MotionEvent e1, MotionEvent e2, float dx, float dy) {
                if (scale <= baseScale * 1.01f) return false;
                matrix.postTranslate(-dx, -dy);
                clamp();
                image.setImageMatrix(matrix);
                overlay.invalidate();
                return true;
            }

            @Override
            public boolean onFling(MotionEvent e1, MotionEvent e2, float vx, float vy) {
                if (scale <= baseScale * 1.01f) return false;
                matrix.getValues(values);
                scroller.forceFinished(true);
                scroller.fling((int) values[2], (int) values[5],
                        (int) -vx, (int) -vy, Integer.MIN_VALUE / 2, Integer.MAX_VALUE / 2,
                        Integer.MIN_VALUE / 2, Integer.MAX_VALUE / 2);
                postInvalidateOnAnimation();
                return true;
            }
        });
    }

    void setPageIndex(int index) {
        this.page = index;
    }

    int getPageIndex() {
        return page;
    }

    void setAspect(float a) {
        if (a <= 0) return;
        if (Math.abs(a - aspect) > 0.0001f) {
            aspect = a;
            requestLayout();
        }
    }

    void setAnnotations(List<Annot> anns) {
        this.annotations = anns == null ? Collections.emptyList() : anns;
        overlay.invalidate();
    }

    void setDrawMode(boolean on, int type, int color, float width) {
        this.drawMode = on;
        this.liveType = type;
        this.drawColor = color;
        this.penWidth = type == Annot.HIGHLIGHT ? 0.045f : 0.005f;
        this.liveWidth = this.penWidth;
        overlay.invalidate();
    }

    boolean isDrawMode() {
        return drawMode;
    }

    void setDrawCallback(DrawCallback cb) {
        this.drawCallback = cb;
    }

    void setTextSize(float size) {
        this.textSize = size;
    }

    float getTextSize() {
        return textSize;
    }

    int getDrawColor() {
        return drawColor;
    }

    void setDrawColor(int color) {
        this.drawColor = color;
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        int w = MeasureSpec.getSize(widthSpec);
        int h = Math.max(1, Math.round(w * aspect));
        super.onMeasure(
                MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(h, MeasureSpec.EXACTLY));
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        super.onSizeChanged(w, h, ow, oh);
        if (bitmapW > 0) image.post(this::applyBase);
    }

    @Override
    public void computeScroll() {
        if (scroller.computeScrollOffset()) {
            matrix.getValues(values);
            matrix.postTranslate(scroller.getCurrX() - values[2], scroller.getCurrY() - values[5]);
            clamp();
            image.setImageMatrix(matrix);
            overlay.invalidate();
            postInvalidateOnAnimation();
        }
    }

    void setTapListener(TapListener l) {
        tapListener = l;
    }

    void setBitmap(Bitmap bmp) {
        bitmapW = bmp.getWidth();
        bitmapH = bmp.getHeight();
        image.setImageBitmap(bmp);
        image.post(this::applyBase);
    }

    void clear() {
        bitmapW = 0;
        image.setImageDrawable(null);
    }

    void setNight(boolean night) {
        if (night) {
            android.graphics.ColorMatrix cm = new android.graphics.ColorMatrix(new float[]{
                    -1, 0, 0, 0, 255,
                    0, -1, 0, 0, 255,
                    0, 0, -1, 0, 255,
                    0, 0, 0, 1, 0});
            image.setColorFilter(new android.graphics.ColorMatrixColorFilter(cm));
        } else {
            image.clearColorFilter();
        }
    }

    private void applyBase() {
        if (bitmapW <= 0 || getWidth() == 0) return;
        baseScale = getWidth() / bitmapW;
        scale = baseScale;
        matrix.reset();
        matrix.setScale(baseScale, baseScale);
        image.setImageMatrix(matrix);
        overlay.invalidate();
    }

    void resetZoom(boolean animate) {
        if (bitmapW <= 0) return;
        scale = baseScale;
        matrix.reset();
        matrix.setScale(baseScale, baseScale);
        image.setImageMatrix(matrix);
        overlay.invalidate();
    }

    private void clamp() {
        if (bitmapW <= 0 || getWidth() == 0) return;
        matrix.getValues(values);
        float vw = getWidth(), vh = getHeight();
        float w = bitmapW * values[0];
        float h = bitmapH * values[4];
        float minX = vw - w;
        float minY = vh - h;
        float tx = values[2], ty = values[5];
        if (w <= vw) tx = minX / 2f;
        else tx = Math.max(minX, Math.min(0, tx));
        if (h <= vh) ty = minY / 2f;
        else ty = Math.max(minY, Math.min(0, ty));
        values[2] = tx;
        values[5] = ty;
        matrix.setValues(values);
    }

    private Paint paintFor(int type, int color, float widthNorm) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        if (type == Annot.TEXT) {
            p.setStyle(Paint.Style.FILL);
            p.setColor(color);
            p.setTextSize(widthNorm * getWidth());
        } else {
            p.setStyle(Paint.Style.STROKE);
            p.setColor(color);
            p.setStrokeWidth(widthNorm * getWidth());
            p.setStrokeCap(type == Annot.HIGHLIGHT ? Paint.Cap.BUTT : Paint.Cap.ROUND);
            p.setStrokeJoin(Paint.Join.ROUND);
            if (type == Annot.HIGHLIGHT) p.setAlpha(110);
        }
        return p;
    }

    private Path buildPath(List<float[]> pts) {
        Path path = new Path();
        float[] buf = new float[2];
        for (int i = 0; i < pts.size(); i++) {
            buf[0] = pts.get(i)[0] * bitmapW;
            buf[1] = pts.get(i)[1] * bitmapH;
            if (i == 0) {
                matrix.mapPoints(buf);
                path.moveTo(buf[0], buf[1]);
            } else {
                matrix.mapPoints(buf);
                path.lineTo(buf[0], buf[1]);
            }
        }
        return path;
    }

    private void drawAnnotations(Canvas canvas, List<Annot> anns) {
        if (anns.isEmpty() || bitmapW <= 0) return;
        for (Annot a : anns) {
            if (a.type == Annot.TEXT) {
                if (a.text == null || a.text.isEmpty()) continue;
                float[] pt = {a.points.get(0)[0] * bitmapW, a.points.get(0)[1] * bitmapH};
                matrix.mapPoints(pt);
                Paint p = paintFor(Annot.TEXT, a.color, a.size);
                canvas.drawText(a.text, pt[0], pt[1], p);
            } else {
                canvas.drawPath(buildPath(a.points), paintFor(a.type, a.color, a.width));
            }
        }
    }

    private void toNormalized(float vx, float vy, float[] out) {
        matrix.invert(inverse);
        float[] pt = {vx, vy};
        inverse.mapPoints(pt);
        out[0] = Math.max(0f, Math.min(1f, pt[0] / bitmapW));
        out[1] = Math.max(0f, Math.min(1f, pt[1] / bitmapH));
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (drawMode && page >= 0 && drawCallback != null) {
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    liveStroke = new ArrayList<>();
                    liveColor = drawColor;
                    liveWidth = liveType == Annot.HIGHLIGHT ? 0.045f : penWidth;
                    float[] n0 = new float[2];
                    toNormalized(event.getX(), event.getY(), n0);
                    liveStroke.add(n0);
                    touchDownX = event.getX();
                    touchDownY = event.getY();
                    moved = false;
                    requestDisallowInterceptTouchEvent(true);
                    overlay.invalidate();
                    return true;
                case MotionEvent.ACTION_MOVE:
                    if (liveStroke != null) {
                        float[] n = new float[2];
                        toNormalized(event.getX(), event.getY(), n);
                        float[] last = liveStroke.get(liveStroke.size() - 1);
                        if (Math.abs(event.getX() - touchDownX) > 8
                                || Math.abs(event.getY() - touchDownY) > 8) moved = true;
                        liveStroke.add(n);
                        overlay.invalidate();
                    }
                    return true;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    requestDisallowInterceptTouchEvent(false);
                    if (liveStroke != null) {
                        if (liveType == Annot.TEXT) {
                            if (!moved) {
                                drawCallback.onTapAt(page, liveStroke.get(0)[0], liveStroke.get(0)[1]);
                            }
                        } else if (liveStroke.size() > 1) {
                            drawCallback.onStrokeDone(page, liveType, liveColor, liveWidth,
                                    new ArrayList<>(liveStroke));
                        }
                        liveStroke = null;
                        overlay.invalidate();
                    }
                    return true;
                default:
                    return true;
            }
        }
        boolean scaled = scale > baseScale * 1.01f;
        if (scaled) requestDisallowInterceptTouchEvent(true);
        scaleDetector.onTouchEvent(event);
        gestureDetector.onTouchEvent(event);
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                lastX = (int) event.getX();
                lastY = (int) event.getY();
                scroller.forceFinished(true);
                break;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                if (scale <= baseScale * 1.01f) requestDisallowInterceptTouchEvent(false);
                break;
            default:
                break;
        }
        return true;
    }
}
