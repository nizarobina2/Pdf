package com.pdfkit.app.util;

import android.content.Context;
import android.widget.Toast;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.pdfkit.app.R;

public class Ui {

    public static String formatSize(long bytes) {
        if (bytes < 1024) return bytes + " B";
        if (bytes < 1024 * 1024) return bytes / 1024 + " KB";
        return String.format(java.util.Locale.US, "%.1f MB", bytes / (1024f * 1024f));
    }

    public static void toast(Context c, String msg) {
        Toast.makeText(c, msg, Toast.LENGTH_SHORT).show();
    }

    public static void confirm(Context c, String title, String msg, Runnable onYes) {
        new MaterialAlertDialogBuilder(c)
                .setTitle(title)
                .setMessage(msg)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.done, (d, w) -> onYes.run())
                .show();
    }

    public static void error(Context c, Throwable t) {
        android.util.Log.e("PdfKit", "operation failed", t);
        toast(c, c.getString(R.string.generic_error));
    }
}
