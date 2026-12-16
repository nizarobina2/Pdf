package com.pdfkit.app.ui;

import android.os.Bundle;
import android.view.MenuItem;
import android.view.View;
import android.widget.ImageButton;

import androidx.appcompat.app.AppCompatActivity;

import com.pdfkit.app.R;

public abstract class BaseActivity extends AppCompatActivity {

    private android.app.AlertDialog progress;

    protected void setupToolbar(View toolbar) {
        if (toolbar == null) return;
        ImageButton back = toolbar.findViewById(R.id.back);
        if (back != null) back.setOnClickListener(v -> finish());
    }

    protected void showProgress(String msg) {
        hideProgress();
        android.widget.LinearLayout box = new android.widget.LinearLayout(this);
        box.setOrientation(android.widget.LinearLayout.HORIZONTAL);
        box.setGravity(android.view.Gravity.CENTER);
        int pad = (int) (getResources().getDisplayMetrics().density * 24);
        box.setPadding(pad, pad, pad, pad);
        android.widget.ProgressBar pb = new android.widget.ProgressBar(this);
        box.addView(pb);
        android.widget.TextView tv = new android.widget.TextView(this);
        tv.setText(msg);
        tv.setPadding(pad / 2, 0, 0, 0);
        tv.setTextColor(com.pdfkit.app.util.Ui.themeColor(this,
                com.google.android.material.R.attr.colorOnSurface));
        box.addView(tv);
        progress = new KitDialog.Builder(this)
                .setView(box)
                .setCancelable(false)
                .create();
        progress.show();
    }

    protected void hideProgress() {
        if (progress != null) {
            try {
                progress.dismiss();
            } catch (Exception ignored) {
            }
            progress = null;
        }
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        if (item.getItemId() == android.R.id.home) {
            finish();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }
}
