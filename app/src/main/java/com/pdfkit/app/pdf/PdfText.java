package com.pdfkit.app.pdf;

import android.content.Context;
import android.net.Uri;

import com.tom_roush.pdfbox.pdmodel.PDDocument;
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException;
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.outline.PDDocumentOutline;
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.outline.PDOutlineItem;
import com.tom_roush.pdfbox.text.PDFTextStripper;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

public final class PdfText {

    public static class OutlineNode {
        public final String title;
        public final int pageIndex;

        OutlineNode(String title, int pageIndex) {
            this.title = title;
            this.pageIndex = pageIndex;
        }
    }

    public static class TextMatch {
        public final int pageIndex;
        public final String snippet;

        public TextMatch(int pageIndex, String snippet) {
            this.pageIndex = pageIndex;
            this.snippet = snippet;
        }
    }

    private PdfText() {
    }

    public static boolean isEncrypted(Context ctx, Uri uri) {
        PDDocument doc = null;
        try (InputStream in = ctx.getContentResolver().openInputStream(uri)) {
            doc = PDDocument.load(in);
            return false;
        } catch (InvalidPasswordException e) {
            return true;
        } catch (Exception e) {
            return false;
        } finally {
            close(doc);
        }
    }

    public static PDDocument load(Context ctx, Uri uri, String password) throws Exception {
        InputStream in = ctx.getContentResolver().openInputStream(uri);
        try {
            return password == null ? PDDocument.load(in) : PDDocument.load(in, password);
        } catch (Exception e) {
            try {
                in.close();
            } catch (Exception ignored) {
            }
            throw e;
        }
    }

    public static File decryptToCache(Context ctx, Uri uri, String password) throws Exception {
        PDDocument doc = load(ctx, uri, password);
        try {
            if (doc.isEncrypted()) doc.setAllSecurityToBeRemoved(true);
            File out = new File(ctx.getCacheDir(),
                    "open_" + Integer.toHexString(uri.hashCode()) + ".pdf");
            doc.save(out);
            return out;
        } finally {
            close(doc);
        }
    }

    public static List<OutlineNode> outline(PDDocument doc) {
        List<OutlineNode> out = new ArrayList<>();
        try {
            PDDocumentOutline ol = doc.getDocumentCatalog().getDocumentOutline();
            if (ol == null) return out;
            collect(doc, ol.getFirstChild(), out, 0);
        } catch (Exception ignored) {
        }
        return out;
    }

    private static void collect(PDDocument doc, PDOutlineItem item,
                                List<OutlineNode> out, int depth) {
        while (item != null && out.size() < 300) {
            try {
                com.tom_roush.pdfbox.pdmodel.PDPage page = item.findDestinationPage(doc);
                int idx = page != null ? doc.getPages().indexOf(page) : -1;
                if (idx >= 0) out.add(new OutlineNode(item.getTitle(), idx));
            } catch (Exception ignored) {
            }
            if (depth < 3) collect(doc, item.getFirstChild(), out, depth + 1);
            item = item.getNextSibling();
        }
    }

    public static String pageText(PDDocument doc, int pageIndexZeroBased) throws Exception {
        PDFTextStripper stripper = new PDFTextStripper();
        stripper.setStartPage(pageIndexZeroBased + 1);
        stripper.setEndPage(pageIndexZeroBased + 1);
        return stripper.getText(doc);
    }

    public static List<TextMatch> search(PDDocument doc, String query, int maxPages,
                                         android.os.CancellationSignal unused) throws Exception {
        List<TextMatch> out = new ArrayList<>();
        PDFTextStripper stripper = new PDFTextStripper();
        String q = query.toLowerCase();
        int n = Math.min(maxPages, doc.getNumberOfPages());
        for (int i = 1; i <= n; i++) {
            stripper.setStartPage(i);
            stripper.setEndPage(i);
            String text = stripper.getText(doc);
            if (text == null) continue;
            String lower = text.toLowerCase();
            int at = 0;
            while (at < lower.length() && out.size() < 100) {
                int hit = lower.indexOf(q, at);
                if (hit < 0) break;
                int from = Math.max(0, hit - 30);
                int to = Math.min(text.length(), hit + q.length() + 30);
                String snippet = (from > 0 ? "…" : "") +
                        text.substring(from, to).replaceAll("\\s+", " ") + (to < text.length() ? "…" : "");
                out.add(new TextMatch(i - 1, snippet));
                at = hit + q.length();
            }
        }
        return out;
    }

    public static String[] metadata(PDDocument doc) {
        try {
            com.tom_roush.pdfbox.pdmodel.PDDocumentInformation info = doc.getDocumentInformation();
            String created = "";
            try {
                java.util.Calendar c = info.getCreationDate();
                if (c != null) {
                    created = java.text.SimpleDateFormat.getDateTimeInstance(
                            java.text.SimpleDateFormat.MEDIUM, java.text.SimpleDateFormat.SHORT).format(c.getTime());
                }
            } catch (Exception ignored) {
            }
            return new String[]{
                    nz(info.getTitle()), nz(info.getAuthor()), nz(info.getSubject()),
                    nz(info.getCreator()), created
            };
        } catch (Exception e) {
            return new String[]{"", "", "", "", ""};
        }
    }

    private static String nz(String s) {
        return s == null ? "" : s.trim();
    }

    public static void close(PDDocument doc) {
        if (doc != null) {
            try {
                doc.close();
            } catch (Exception ignored) {
            }
        }
    }

    public static String extractAll(Context ctx, Uri uri, String password,
                                    android.widget.TextView progressView) throws Exception {
        PDDocument doc = load(ctx, uri, password);
        try {
            PDFTextStripper stripper = new PDFTextStripper();
            stripper.setStartPage(1);
            stripper.setEndPage(doc.getNumberOfPages());
            return stripper.getText(doc);
        } finally {
            close(doc);
        }
    }
}
