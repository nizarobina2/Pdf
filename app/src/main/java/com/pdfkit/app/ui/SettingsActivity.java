package com.pdfkit.app.ui;

import android.os.Bundle;
import android.view.View;
import android.widget.TextView;

import com.google.android.material.chip.ChipGroup;
import com.pdfkit.app.BuildConfig;
import com.pdfkit.app.R;
import com.pdfkit.app.util.Prefs;

public class SettingsActivity extends BaseActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_settings);

        com.google.android.material.appbar.MaterialToolbar toolbar = findViewById(R.id.toolbar);
        setupToolbar(toolbar);
        ((TextView) findViewById(R.id.title)).setText(R.string.settings);

        ChipGroup themeGroup = findViewById(R.id.theme_group);
        int mode = Prefs.getThemeMode(this);
        if (mode == Prefs.THEME_LIGHT) {
            themeGroup.check(R.id.theme_light);
        } else if (mode == Prefs.THEME_DARK) {
            themeGroup.check(R.id.theme_dark);
        } else {
            themeGroup.check(R.id.theme_system);
        }
        themeGroup.setOnCheckedChangeListener((g, id) -> {
            int m = Prefs.THEME_SYSTEM;
            if (id == R.id.theme_light) m = Prefs.THEME_LIGHT;
            else if (id == R.id.theme_dark) m = Prefs.THEME_DARK;
            Prefs.setThemeMode(this, m);
            recreate();
        });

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
}
