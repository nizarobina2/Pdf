package com.pdfkit.app.data;

import android.net.Uri;

public class PdfItem {
    public final Uri uri;
    public final String name;
    public final long size;
    public final long modified;
    public boolean selected;

    public PdfItem(Uri uri, String name, long size, long modified) {
        this.uri = uri;
        this.name = name;
        this.size = size;
        this.modified = modified;
    }
}
