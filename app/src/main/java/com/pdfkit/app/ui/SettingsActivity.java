package com.pdfkit.app.ui;

import android.os.Bundle;
import android.view.View;
import android.widget.TextView;

import com.pdfkit.app.BuildConfig;
import com.pdfkit.app.R;
import com.pdfkit.app.util.Prefs;

public class SettingsActivity extends BaseActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_settings);

        View toolbar = findViewById(R.id.toolbar);
        setupToolbar(toolbar);
        ((TextView) findViewById(R.id.title)).setText(R.string.settings);

        TextView[] pills = {
                findViewById(R.id.theme_system),
                findViewById(R.id.theme_light),
                findViewById(R.id.theme_dark)
        };
        int mode = Prefs.getThemeMode(this);
        int checked = mode == Prefs.THEME_LIGHT ? 1 : mode == Prefs.THEME_DARK ? 2 : 0;
        stylePills(pills, checked);
        for (int i = 0; i < pills.length; i++) {
            final int idx = i;
            pills[i].setOnClickListener(v -> {
                stylePills(pills, idx);
                int m = idx == 1 ? Prefs.THEME_LIGHT : idx == 2 ? Prefs.THEME_DARK : Prefs.THEME_SYSTEM;
                if (m != Prefs.getThemeMode(this)) {
                    Prefs.setThemeMode(this, m);
                    recreate();
                }
            });
        }

        View proRow = findViewById(R.id.pro_row);
        TextView proState = findViewById(R.id.pro_state);
        proState.setText(Prefs.isPro(this) ? R.string.pro_active : R.string.upgrade_to_pro);
        proRow.setOnClickListener(v ->
                startActivity(new android.content.Intent(this, ProActivity.class)));

        TextView about = findViewById(R.id.about_msg);
        about.setText(R.string.about_msg);

        ((TextView) findViewById(R.id.version)).setText(
                getString(R.string.version) + "  " + BuildConfig.VERSION_NAME);
    }

    private void stylePills(TextView[] pills, int checked) {
        for (int i = 0; i < pills.length; i++) {
            boolean active = i == checked;
            pills[i].setBackgroundResource(active
                    ? R.drawable.bg_btn_primary : R.drawable.bg_chip);
            pills[i].setTextColor(com.pdfkit.app.util.Ui.themeColor(this,
                    active ? com.google.android.material.R.attr.colorOnPrimary
                           : com.google.android.material.R.attr.colorOnSurface));
        }
    }
}
