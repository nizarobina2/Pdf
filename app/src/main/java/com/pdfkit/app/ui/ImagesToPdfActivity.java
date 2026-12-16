package com.pdfkit.app.ui;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.pdf.PdfDocument;
import android.net.Uri;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.exifinterface.media.ExifInterface;
import androidx.recyclerview.widget.ItemTouchHelper;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButton;
import com.pdfkit.app.PdfKitApp;
import com.pdfkit.app.R;
import com.pdfkit.app.data.PdfLibrary;
import com.pdfkit.app.util.Ui;

import java.io.InputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class ImagesToPdfActivity extends BaseActivity {

    private final List<Uri> images = new ArrayList<>();
    private ImageAdapter adapter;
    private ActivityResultLauncher<String[]> picker;
    private android.widget.RadioGroup pageSizeGroup, qualityGroup;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_images_to_pdf);

        com.google.android.material.appbar.MaterialToolbar toolbar = findViewById(R.id.toolbar);
        setupToolbar(toolbar);
        ((TextView) findViewById(R.id.title)).setText(R.string.images_to_pdf);

        RecyclerView list = findViewById(R.id.images);
        adapter = new ImageAdapter();
        list.setLayoutManager(new LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false));
        list.setAdapter(adapter);

        new ItemTouchHelper(new ItemTouchHelper.SimpleCallback(
                ItemTouchHelper.LEFT | ItemTouchHelper.RIGHT, 0) {
            @Override
            public boolean onMove(@NonNull RecyclerView rv, @NonNull RecyclerView.ViewHolder from,
                                  @NonNull RecyclerView.ViewHolder to) {
                int a = from.getBindingAdapterPosition(), b = to.getBindingAdapterPosition();
                if (a < 0 || b < 0) return false;
                Collections.swap(images, a, b);
                adapter.notifyItemMoved(a, b);
                return true;
            }

            @Override
            public void onSwiped(@NonNull RecyclerView.ViewHolder vh, int dir) {
            }
        }).attachToRecyclerView(list);

        pageSizeGroup = findViewById(R.id.page_size_group);
        qualityGroup = findViewById(R.id.quality_group);

        picker = registerForActivityResult(new ActivityResultContracts.OpenMultipleDocuments(), uris -> {
            if (uris != null) {
                images.addAll(uris);
                adapter.notifyDataSetChanged();
                findViewById(R.id.empty).setVisibility(images.isEmpty() ? View.VISIBLE : View.GONE);
            }
        });

        findViewById(R.id.add_images).setOnClickListener(v ->
                picker.launch(new String[]{"image/*"}));

        MaterialButton save = findViewById(R.id.save);
        save.setOnClickListener(v -> {
            if (images.isEmpty()) {
                Ui.toast(this, getString(R.string.no_files_added));
                return;
            }
            convert();
        });

        if (images.isEmpty()) picker.launch(new String[]{"image/*"});
    }

    private void convert() {
        int quality = 85;
        int id = qualityGroup.getCheckedRadioButtonId();
        if (id == R.id.q_low) quality = 45;
        else if (id == R.id.q_med) quality = 70;
        else if (id == R.id.q_high) quality = 92;
        final int fQuality = quality;

        final boolean a4 = pageSizeGroup.getCheckedRadioButtonId() == R.id.ps_a4;
        final boolean letter = pageSizeGroup.getCheckedRadioButtonId() == R.id.ps_letter;

        showProgress(getString(R.string.processing));
        List<Uri> copy = new ArrayList<>(images);
        PdfKitApp.io().execute(() -> {
            try {
                PdfLibrary.Output out = PdfLibrary.createOutput(this,
                        getString(R.string.images_name,
                                new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date())),
                        "application/pdf");
                writePdf(copy, out, fQuality, a4, letter);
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

    private void writePdf(List<Uri> uris, PdfLibrary.Output out, int quality,
                          boolean a4, boolean letter) throws Exception {
        PdfDocument doc = new PdfDocument();
        try {
            int pageNo = 1;
            for (Uri uri : uris) {
                Bitmap bmp = decode(uri, quality);
                if (bmp == null) continue;
                int pw, ph;
                if (a4) {
                    pw = 595;
                    ph = 842;
                } else if (letter) {
                    pw = 612;
                    ph = 792;
                } else {
                    pw = bmp.getWidth();
                    ph = bmp.getHeight();
                }
                PdfDocument.Page page = doc.startPage(
                        new PdfDocument.PageInfo.Builder(pw, ph, pageNo++).create());
                Canvas canvas = page.getCanvas();
                canvas.drawColor(Color.WHITE);
                float scale = Math.min(pw / (float) bmp.getWidth(), ph / (float) bmp.getHeight());
                int dw = (int) (bmp.getWidth() * scale);
                int dh = (int) (bmp.getHeight() * scale);
                android.graphics.Paint paint = new android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG);
                canvas.drawBitmap(bmp, (pw - dw) / 2f, (ph - dh) / 2f, paint);
                doc.finishPage(page);
                bmp.recycle();
            }
            doc.writeTo(out.stream);
        } finally {
            doc.close();
        }
    }

    private Bitmap decode(Uri uri, int quality) {
        try (InputStream in = getContentResolver().openInputStream(uri)) {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            BitmapFactory.decodeStream(in, null, o);
            o_width = o.outWidth;
            o_height = o.outHeight;
        } catch (Exception e) {
            return null;
        }
        int sample = 1;
        while ((Math.max(o_width, o_height) / sample) > 2200) sample *= 2;
        Bitmap bmp;
        try (InputStream in = getContentResolver().openInputStream(uri)) {
            BitmapFactory.Options o2 = new BitmapFactory.Options();
            o2.inSampleSize = sample;
            bmp = BitmapFactory.decodeStream(in, null, o2);
        } catch (Exception e) {
            return null;
        }
        if (bmp == null) return null;
        int rotation = 0;
        try (InputStream in = getContentResolver().openInputStream(uri)) {
            ExifInterface exif = new ExifInterface(in);
            int ori = exif.getAttributeInt(ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL);
            if (ori == ExifInterface.ORIENTATION_ROTATE_90) rotation = 90;
            else if (ori == ExifInterface.ORIENTATION_ROTATE_180) rotation = 180;
            else if (ori == ExifInterface.ORIENTATION_ROTATE_270) rotation = 270;
        } catch (Exception ignored) {
        }
        if (rotation != 0) {
            android.graphics.Matrix m = new android.graphics.Matrix();
            m.postRotate(rotation);
            Bitmap rot = Bitmap.createBitmap(bmp, 0, 0, bmp.getWidth(), bmp.getHeight(), m, true);
            if (rot != bmp) {
                bmp.recycle();
                bmp = rot;
            }
        }
        return bmp;
    }

    private int o_width;
    private int o_height;

    private class ImageAdapter extends RecyclerView.Adapter<VH> {

        @NonNull
        @Override
        public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View v = LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.item_image_thumb, parent, false);
            return new VH(v);
        }

        @Override
        public void onBindViewHolder(@NonNull VH h, int position) {
            Uri uri = images.get(position);
            h.thumb.setImageDrawable(null);
            PdfKitApp.io().execute(() -> {
                Bitmap bmp = decodeForThumb(uri);
                h.thumb.post(() -> {
                    if (bmp != null) h.thumb.setImageBitmap(bmp);
                });
            });
            h.remove.setOnClickListener(v -> {
                int pos = h.getBindingAdapterPosition();
                if (pos >= 0 && pos < images.size()) {
                    images.remove(pos);
                    adapter.notifyItemRemoved(pos);
                    findViewById(R.id.empty).setVisibility(images.isEmpty() ? View.VISIBLE : View.GONE);
                }
            });
            h.order.setText(String.valueOf(position + 1));
        }

        @Override
        public int getItemCount() {
            return images.size();
        }
    }

    private Bitmap decodeForThumb(Uri uri) {
        try (InputStream in = getContentResolver().openInputStream(uri)) {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            BitmapFactory.decodeStream(in, null, o);
            o_height = o.outHeight;
            o_width = o.outWidth;
        } catch (Exception e) {
            return null;
        }
        int sample = 1;
        while (Math.max(o_width, o_height) / sample > 320) sample *= 2;
        try (InputStream in = getContentResolver().openInputStream(uri)) {
            BitmapFactory.Options o2 = new BitmapFactory.Options();
            o2.inSampleSize = sample;
            return BitmapFactory.decodeStream(in, null, o2);
        } catch (Exception e) {
            return null;
        }
    }

    private static class VH extends RecyclerView.ViewHolder {
        final ImageView thumb;
        final ImageButton remove;
        final TextView order;

        VH(@NonNull View v) {
            super(v);
            thumb = v.findViewById(R.id.thumb);
            remove = v.findViewById(R.id.remove);
            order = v.findViewById(R.id.order);
        }
    }
}
