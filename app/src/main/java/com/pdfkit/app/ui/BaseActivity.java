package com.pdfkit.app.ui;

import android.os.Bundle;
import android.view.MenuItem;
import android.view.View;

import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.Toolbar;

import com.google.android.material.appbar.MaterialToolbar;
import com.pdfkit.app.R;

public abstract class BaseActivity extends AppCompatActivity {

    private androidx.appcompat.app.AlertDialog progress;

    protected void setupToolbar(MaterialToolbar toolbar) {
        setSupportActionBar(toolbar);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
            getSupportActionBar().setDisplayShowTitleEnabled(false);
        }
        toolbar.setNavigationOnClickListener(v -> finish());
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
        tv.setTextColor(getResources().getColor(R.color.on_surface_light));
        box.addView(tv);
        progress = new com.google.android.material.dialog.MaterialAlertDialogBuilder(this)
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
