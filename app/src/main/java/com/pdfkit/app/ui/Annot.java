package com.pdfkit.app.ui;

import java.util.ArrayList;
import java.util.List;

public class Annot {

    public static final int PEN = 0;
    public static final int HIGHLIGHT = 1;
    public static final int TEXT = 2;

    public final int type;
    public final int color;
    public final float width;
    public final List<float[]> points;
    public final String text;
    public final float size;

    public Annot(int type, int color, float width, List<float[]> points) {
        this(type, color, width, points, null, 0f);
    }

    public Annot(int type, int color, float size, String text, float x, float y) {
        List<float[]> pts = new ArrayList<>();
        pts.add(new float[]{x, y});
        this.type = type;
        this.color = color;
        this.width = size;
        this.points = pts;
        this.text = text;
        this.size = size;
    }

    private Annot(int type, int color, float width, List<float[]> points,
                  String text, float size) {
        this.type = type;
        this.color = color;
        this.width = width;
        this.points = points;
        this.text = text;
        this.size = size;
    }
}
