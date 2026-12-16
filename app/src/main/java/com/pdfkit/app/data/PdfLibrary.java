package com.pdfkit.app.data;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.os.ParcelFileDescriptor;
import android.provider.MediaStore;

import com.pdfkit.app.R;
import com.pdfkit.app.util.Ui;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;

public final class PdfLibrary {

    private static final String SUBDIR = "PDF Kit";
    private static final int THUMB_CACHE_BYTES = 24 * 1024 * 1024;

    private static final android.util.LruCache<String, Bitmap> THUMBS =
            new android.util.LruCache<String, Bitmap>(THUMB_CACHE_BYTES) {
                @Override
                protected int sizeOf(String key, Bitmap value) {
                    return value.getByteCount();
                }
            };

    private PdfLibrary() {
    }

    public static List<PdfItem> queryPdfs(Context ctx) {
        List<PdfItem> out = new ArrayList<>();
        ContentResolver cr = ctx.getContentResolver();
        Uri collection = MediaStore.Files.getContentUri("external");
        String[] proj = {MediaStore.Files.FileColumns._ID,
                MediaStore.Files.FileColumns.DISPLAY_NAME,
                MediaStore.Files.FileColumns.SIZE,
                MediaStore.Files.FileColumns.DATE_MODIFIED};
        String sel = MediaStore.Files.FileColumns.MIME_TYPE + "=?";
        try (android.database.Cursor cur = cr.query(collection, proj, sel,
                new String[]{"application/pdf"},
                MediaStore.Files.FileColumns.DATE_MODIFIED + " DESC")) {
            if (cur != null) {
                while (cur.moveToNext()) {
                    long id = cur.getLong(0);
                    String name = cur.getString(1);
                    long size = cur.getLong(2);
                    long mod = cur.getLong(3);
                    Uri uri = android.content.ContentUris.withAppendedId(collection, id);
                    out.add(new PdfItem(uri, name == null ? "document.pdf" : name, size, mod));
                }
            }
        } catch (Exception ignored) {
        }
        return out;
    }

    public static Bitmap getThumbnail(Context ctx, Uri uri) {
        synchronized (THUMBS) {
            Bitmap hit = THUMBS.get(uri.toString());
            if (hit != null) return hit;
        }
        Bitmap bmp = null;
        try (ParcelFileDescriptor pfd = ctx.getContentResolver().openFileDescriptor(uri, "r")) {
            if (pfd != null) {
                android.graphics.pdf.PdfRenderer renderer = new android.graphics.pdf.PdfRenderer(pfd);
                if (renderer.getPageCount() > 0) {
                    android.graphics.pdf.PdfRenderer.Page page = renderer.openPage(0);
                    int w = 240;
                    int h = Math.max(1, (int) (page.getHeight() * (w / (float) page.getWidth())));
                    bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
                    bmp.eraseColor(android.graphics.Color.WHITE);
                    page.render(bmp, null, null, android.graphics.pdf.PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
                    page.close();
                }
                renderer.close();
            }
        } catch (Exception e) {
            bmp = null;
        }
        if (bmp != null) {
            synchronized (THUMBS) {
                THUMBS.put(uri.toString(), bmp);
            }
        }
        return bmp;
    }

    public static void evictThumbnail(Uri uri) {
        synchronized (THUMBS) {
            THUMBS.remove(uri.toString());
        }
    }

    public static class Output {
        public OutputStream stream;
        public Uri pendingUri;
        public File file;
        public String displayName;

        void close() {
            if (stream != null) {
                try {
                    stream.close();
                } catch (IOException ignored) {
                }
                stream = null;
            }
        }
    }

    public static Output createOutput(Context ctx, String displayName, String mime) throws IOException {
        Output out = new Output();
        out.displayName = uniqueName(ctx, displayName);
        ContentResolver cr = ctx.getContentResolver();
        if (Build.VERSION.SDK_INT >= 29) {
            ContentValues cv = new ContentValues();
            cv.put(MediaStore.MediaColumns.DISPLAY_NAME, out.displayName);
            cv.put(MediaStore.MediaColumns.MIME_TYPE, mime);
            cv.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/" + SUBDIR);
            cv.put(MediaStore.MediaColumns.IS_PENDING, 1);
            Uri uri = cr.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv);
            if (uri == null) throw new IOException("insert failed");
            out.pendingUri = uri;
            OutputStream os = cr.openOutputStream(uri);
            if (os == null) throw new IOException("stream failed");
            out.stream = os;
        } else {
            File dir = new File(Environment.getExternalStoragePublicDirectory(
                    Environment.DIRECTORY_DOCUMENTS), SUBDIR);
            if (!dir.exists() && !dir.mkdirs()) throw new IOException("mkdirs failed");
            File f = new File(dir, out.displayName);
            int n = 1;
            while (f.exists()) {
                f = new File(dir, variantName(out.displayName, n++));
            }
            out.file = f;
            out.stream = new FileOutputStream(f);
        }
        return out;
    }

    private static String variantName(String name, int n) {
        int dot = name.lastIndexOf('.');
        if (dot <= 0) return name + " (" + n + ")";
        return name.substring(0, dot) + " (" + n + ")" + name.substring(dot);
    }

    private static String uniqueName(Context ctx, String name) {
        String base = name;
        String ext = "";
        int dot = name.lastIndexOf('.');
        if (dot > 0) {
            base = name.substring(0, dot);
            ext = name.substring(dot);
        }
        List<PdfItem> existing = queryPdfs(ctx);
        java.util.Set<String> names = new java.util.HashSet<>();
        for (PdfItem it : existing) names.add(it.name.toLowerCase());
        String candidate = name;
        int n = 1;
        while (names.contains(candidate.toLowerCase())) {
            candidate = variantName(name, ++n);
        }
        return candidate;
    }

    public static Uri finishOutput(Context ctx, Output out) throws IOException {
        out.close();
        if (out.pendingUri != null) {
            ContentValues cv = new ContentValues();
            cv.put(MediaStore.MediaColumns.IS_PENDING, 0);
            ctx.getContentResolver().update(out.pendingUri, cv, null, null);
            return out.pendingUri;
        }
        if (out.file != null) {
            android.media.MediaScannerConnection.scanFile(ctx, new String[]{out.file.getAbsolutePath()},
                    new String[]{"application/pdf"}, null);
            return Uri.fromFile(out.file);
        }
        return null;
    }

    public static void abortOutput(Context ctx, Output out) {
        out.close();
        if (out.pendingUri != null) {
            try {
                ctx.getContentResolver().delete(out.pendingUri, null, null);
            } catch (Exception ignored) {
            }
        }
        if (out.file != null) out.file.delete();
    }

    public static boolean delete(Context ctx, Uri uri) {
        try {
            if ("file".equals(uri.getScheme())) {
                return new File(uri.getPath()).delete();
            }
            return ctx.getContentResolver().delete(uri, null, null) > 0;
        } catch (Exception e) {
            Ui.error(ctx, e);
            return false;
        }
    }

    public static boolean rename(Context ctx, Uri uri, String newName) {
        try {
            ContentValues cv = new ContentValues();
            cv.put(MediaStore.MediaColumns.DISPLAY_NAME, newName);
            ctx.getContentResolver().update(uri, cv, null, null);
            evictThumbnail(uri);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    public static String queryName(Context ctx, Uri uri) {
        if ("file".equals(uri.getScheme())) {
            String p = uri.getLastPathSegment();
            return p == null ? "document.pdf" : new File(p).getName();
        }
        try (android.database.Cursor c = ctx.getContentResolver().query(uri,
                new String[]{MediaStore.MediaColumns.DISPLAY_NAME}, null, null, null)) {
            if (c != null && c.moveToFirst()) {
                String n = c.getString(0);
                if (n != null) return n;
            }
        } catch (Exception ignored) {
        }
        return "document.pdf";
    }

    public static long querySize(Context ctx, Uri uri) {
        try (ParcelFileDescriptor pfd = ctx.getContentResolver().openFileDescriptor(uri, "r")) {
            return pfd != null ? pfd.getStatSize() : 0;
        } catch (Exception e) {
            return 0;
        }
    }

    public static void sharePdf(Context ctx, Uri uri) {
        try {
            String name = queryName(ctx, uri);
            File dir = new File(ctx.getCacheDir(), "shared");
            if (!dir.exists()) dir.mkdirs();
            File copy = new File(dir, name);
            try (InputStream in = ctx.getContentResolver().openInputStream(uri);
                 OutputStream os = new FileOutputStream(copy)) {
                byte[] buf = new byte[8192];
                int r;
                while ((r = in.read(buf)) > 0) os.write(buf, 0, r);
            }
            Uri shareUri = androidx.core.content.FileProvider.getUriForFile(ctx,
                    ctx.getPackageName() + ".fileprovider", copy);
            android.content.Intent send = new android.content.Intent(android.content.Intent.ACTION_SEND);
            send.setType("application/pdf");
            send.putExtra(android.content.Intent.EXTRA_STREAM, shareUri);
            send.addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION);
            ctx.startActivity(android.content.Intent.createChooser(send, ctx.getString(R.string.share)));
        } catch (Exception e) {
            Ui.error(ctx, e);
        }
    }

    public static void sharePdfs(Context ctx, java.util.List<Uri> uris) {
        try {
            ArrayList<Uri> shareUris = new ArrayList<>();
            File dir = new File(ctx.getCacheDir(), "shared");
            if (!dir.exists()) dir.mkdirs();
            for (Uri uri : uris) {
                String name = queryName(ctx, uri);
                File copy = new File(dir, System.nanoTime() + "_" + name);
                try (InputStream in = ctx.getContentResolver().openInputStream(uri);
                     OutputStream os = new FileOutputStream(copy)) {
                    byte[] buf = new byte[8192];
                    int r;
                    while ((r = in.read(buf)) > 0) os.write(buf, 0, r);
                }
                shareUris.add(androidx.core.content.FileProvider.getUriForFile(ctx,
                        ctx.getPackageName() + ".fileprovider", copy));
            }
            android.content.Intent send = new android.content.Intent(android.content.Intent.ACTION_SEND_MULTIPLE);
            send.setType("application/pdf");
            send.putParcelableArrayListExtra(android.content.Intent.EXTRA_STREAM, shareUris);
            send.addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION);
            ctx.startActivity(android.content.Intent.createChooser(send, ctx.getString(R.string.share)));
        } catch (Exception e) {
            Ui.error(ctx, e);
        }
    }
}
