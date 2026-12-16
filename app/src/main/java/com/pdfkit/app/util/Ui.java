package com.pdfkit.app.util;

import android.content.Context;
import android.widget.Toast;

import com.pdfkit.app.R;
import com.pdfkit.app.ui.KitDialog;

public class Ui {

    public static String formatSize(long bytes) {
        if (bytes < 1024) return bytes + " B";
        if (bytes < 1024 * 1024) return bytes / 1024 + " KB";
        return String.format(java.util.Locale.US, "%.1f MB", bytes / (1024f * 1024f));
    }

    public static void toast(Context c, String msg) {
        Toast.makeText(c, msg, Toast.LENGTH_SHORT).show();
    }

    public static int themeColor(Context c, int attr) {
        android.util.TypedValue tv = new android.util.TypedValue();
        if (c.getTheme().resolveAttribute(attr, tv, true)) {
            if (tv.type >= android.util.TypedValue.TYPE_FIRST_COLOR_INT
                    && tv.type <= android.util.TypedValue.TYPE_LAST_COLOR_INT) {
                return tv.data;
            }
            try {
                return c.getColor(tv.resourceId);
            } catch (Exception ignored) {
            }
        }
        return 0xFF000000;
    }

    public static void confirm(Context c, String title, String msg, Runnable onYes) {
        new KitDialog.Builder(c)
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
