package com.pdfkit.app.ui;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Matrix;
import android.graphics.drawable.Drawable;
import android.util.AttributeSet;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.OverScroller;

import com.pdfkit.app.R;

public class PageView extends FrameLayout {

    public interface TapListener {
        void onSingleTap();
    }

    final ImageView image;
    private TapListener tapListener;
    private final Matrix matrix = new Matrix();
    private final float[] values = new float[9];

    private float baseScale = 1f;
    private float scale = 1f;
    private static final float MAX_SCALE = 4f;

    private ScaleGestureDetector scaleDetector;
    private GestureDetector gestureDetector;
    private final OverScroller scroller;

    private int lastX, lastY;
    private float bitmapW, bitmapH;

    public PageView(Context context) {
        this(context, null);
    }

    public PageView(Context context, AttributeSet attrs) {
        super(context, attrs);
        inflate(context, R.layout.view_page, this);
        image = findViewById(R.id.page_image);
        image.setScaleType(ImageView.ScaleType.MATRIX);
        scroller = new OverScroller(context);

        scaleDetector = new ScaleGestureDetector(context, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            @Override
            public boolean onScale(ScaleGestureDetector detector) {
                if (bitmapW <= 0) return true;
                float factor = detector.getScaleFactor();
                float target = scale * factor;
                if (target < baseScale * 0.9f && factor < 1f) return true;
                target = Math.min(target, MAX_SCALE);
                float px = detector.getFocusX(), py = detector.getFocusY();
                matrix.getValues(values);
                float dx = (px - values[2]) * (target / scale - 1);
                float dy = (py - values[5]) * (target / scale - 1);
                scale = target;
                matrix.postScale(factor, factor, px, py);
                matrix.postTranslate(dx * 0f, dy * 0f);
                clamp();
                image.setImageMatrix(matrix);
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
                return true;
            }

            @Override
            public boolean onScroll(MotionEvent e1, MotionEvent e2, float dx, float dy) {
                if (scale <= baseScale * 1.01f) return false;
                matrix.postTranslate(-dx, -dy);
                clamp();
                image.setImageMatrix(matrix);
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

    @Override
    public void computeScroll() {
        if (scroller.computeScrollOffset()) {
            matrix.getValues(values);
            matrix.postTranslate(scroller.getCurrX() - values[2], scroller.getCurrY() - values[5]);
            clamp();
            image.setImageMatrix(matrix);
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
        float vw = getWidth(), vh = getHeight();
        baseScale = vw / bitmapW;
        scale = baseScale;
        matrix.reset();
        matrix.setScale(baseScale, baseScale);
        matrix.postTranslate(0, Math.max(0, (vh - bitmapH * baseScale) / 2f));
        image.setImageMatrix(matrix);
    }

    void resetZoom(boolean animate) {
        scale = baseScale;
        matrix.getValues(values);
        float tx = values[2], ty = values[5];
        matrix.reset();
        matrix.setScale(baseScale, baseScale);
        matrix.postTranslate(0, Math.max(0, (getHeight() - bitmapH * baseScale) / 2f));
        image.setImageMatrix(matrix);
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

    @Override
    public boolean onTouchEvent(MotionEvent event) {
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
