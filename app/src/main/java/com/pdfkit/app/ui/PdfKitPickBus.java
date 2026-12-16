package com.pdfkit.app.ui;

import android.net.Uri;

import java.util.ArrayList;
import java.util.List;

public final class PdfKitPickBus {

    private static List<Uri> current;

    private PdfKitPickBus() {
    }

    public static void dispatch(List<Uri> uris) {
        current = new ArrayList<>(uris);
    }

    public static List<Uri> take() {
        List<Uri> out = current;
        current = null;
        return out;
    }
}
