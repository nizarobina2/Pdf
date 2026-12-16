package com.pdfkit.app.pdf;

import android.net.Uri;

public class PageRef {
    public final Uri uri;
    public final int pageIndex;
    public int rotation;

    public PageRef(Uri uri, int pageIndex, int rotation) {
        this.uri = uri;
        this.pageIndex = pageIndex;
        this.rotation = rotation;
    }
}
