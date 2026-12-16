package com.pdfkit.app.ui;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.pdf.PdfDocument;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.widget.EditText;
import android.widget.SeekBar;
import android.widget.TextView;

import com.google.android.material.button.MaterialButton;
import com.pdfkit.app.PdfKitApp;
import com.pdfkit.app.R;
import com.pdfkit.app.data.PdfLibrary;
import com.pdfkit.app.util.Ui;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class TextToPdfActivity extends BaseActivity {

    private EditText input;
    private TextView sizeLabel;
    private int fontSize = 12;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_text_to_pdf);

        com.google.android.material.appbar.MaterialToolbar toolbar = findViewById(R.id.toolbar);
        setupToolbar(toolbar);
        ((TextView) findViewById(R.id.title)).setText(R.string.text_to_pdf);

        input = findViewById(R.id.input);
        sizeLabel = findViewById(R.id.size_label);
        SeekBar size = findViewById(R.id.font_size);
        size.setProgress(fontSize - 10);
        sizeLabel.setText(fontSize + " pt");
        size.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar sb, int p, boolean b) {
                fontSize = 10 + p;
                sizeLabel.setText(fontSize + " pt");
            }

            public void onStartTrackingTouch(SeekBar sb) {
            }

            public void onStopTrackingTouch(SeekBar sb) {
            }
        });

        MaterialButton save = findViewById(R.id.save);
        save.setOnClickListener(v -> {
            if (input.getText().toString().trim().isEmpty()) {
                Ui.toast(this, getString(R.string.text_hint));
                return;
            }
            save();
        });
    }

    private void save() {
        String text = input.getText().toString();
        showProgress(getString(R.string.saving));
        PdfKitApp.io().execute(() -> {
            try {
                PdfLibrary.Output out = PdfLibrary.createOutput(this,
                        getString(R.string.document_name,
                                new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date())),
                        "application/pdf");
                writeText(text, out);
                PdfLibrary.finishOutput(this, out);
                runOnUiThread(() -> {
                    hideProgress();
                    Ui.toast(this, getString(R.string.done_message));
                    finish();
                });
            } catch (Exception e) {
                runOnUiThread(() -> {
                    hideProgress();
                    Ui.error(this, e);
                });
            }
        });
    }

    private void writeText(String text, PdfLibrary.Output out) throws Exception {
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setColor(Color.BLACK);
        paint.setTextSize(fontSize);
        paint.setTypeface(android.graphics.Typeface.create(android.graphics.Typeface.SANS_SERIF,
                android.graphics.Typeface.NORMAL));

        float margin = 56f;
        float pageW = 595f, pageH = 842f;
        float maxW = pageW - margin * 2;
        float lineHeight = paint.getFontSpacing();
        float maxH = pageH - margin * 2;

        List<String> lines = new ArrayList<>();
        String[] paragraphs = text.replace("\r\n", "\n").split("\n", -1);
        for (String para : paragraphs) {
            if (para.isEmpty()) {
                lines.add("");
                continue;
            }
            int start = 0;
            while (start < para.length()) {
                int end = paint.breakText(para, start, para.length(), true, maxW, null);
                lines.add(para.substring(start, start + end));
                start += end;
            }
        }

        PdfDocument doc = new PdfDocument();
        try {
            int pageNo = 1;
            float y = 0;
            PdfDocument.Page page = doc.startPage(
                    new PdfDocument.PageInfo.Builder((int) pageW, (int) pageH, pageNo).create());
            Canvas canvas = page.getCanvas();
            y = margin;
            for (String line : lines) {
                if (y + lineHeight > pageH - margin) {
                    doc.finishPage(page);
                    pageNo++;
                    page = doc.startPage(
                            new PdfDocument.PageInfo.Builder((int) pageW, (int) pageH, pageNo).create());
                    canvas = page.getCanvas();
                    y = margin;
                }
                if (!line.isEmpty()) canvas.drawText(line, margin, y, paint);
                y += lineHeight;
            }
            doc.finishPage(page);
            doc.writeTo(out.stream);
        } finally {
            doc.close();
        }
    }
}
