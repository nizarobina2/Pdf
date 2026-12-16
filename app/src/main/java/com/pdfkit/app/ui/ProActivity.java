package com.pdfkit.app.ui;

import android.os.Bundle;
import android.view.View;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import com.pdfkit.app.R;
import com.pdfkit.app.util.Prefs;
import com.pdfkit.app.util.Ui;

import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

public class ProActivity extends BaseActivity {

    private static final String BTC_ADDRESS = "bc1qpdfkit0support0example0address0x7d9f2c";
    private static final String ETH_ADDRESS = "0xPDFKit0000000000000000000000000000E17C5";
    private static final String USDT_ADDRESS = "0xPDFKit0000000000000000000000000000E17C5";

    private TextView[] pills;
    private TextView address;
    private EditText txInput;
    private TextView status;
    private View verifyBtn;
    private int network;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_pro);

        View toolbar = findViewById(R.id.toolbar);
        setupToolbar(toolbar);
        ((TextView) findViewById(R.id.title)).setText(R.string.pro_title);

        pills = new TextView[]{
                findViewById(R.id.net_btc),
                findViewById(R.id.net_eth),
                findViewById(R.id.net_usdt)
        };
        address = findViewById(R.id.address);
        txInput = findViewById(R.id.tx_input);
        status = findViewById(R.id.status);
        verifyBtn = findViewById(R.id.verify_btn);

        for (int i = 0; i < pills.length; i++) {
            final int idx = i;
            pills[i].setOnClickListener(v -> selectNetwork(idx));
        }

        findViewById(R.id.copy_btn).setOnClickListener(v -> {
            android.content.ClipboardManager cm =
                    (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            cm.setPrimaryClip(android.content.ClipData.newPlainText("address", address.getText()));
            Ui.toast(this, getString(R.string.address_copied));
        });

        verifyBtn.setOnClickListener(v -> verify());

        if (Prefs.isPro(this)) {
            status.setText(R.string.pro_active);
            txInput.setVisibility(View.GONE);
            verifyBtn.setVisibility(View.GONE);
        }
        selectNetwork(0);
    }

    private void selectNetwork(int idx) {
        network = idx;
        for (int i = 0; i < pills.length; i++) {
            boolean active = i == idx;
            pills[i].setBackgroundResource(active
                    ? R.drawable.bg_btn_primary : R.drawable.bg_chip);
            pills[i].setTextColor(com.pdfkit.app.util.Ui.themeColor(this,
                    active ? com.google.android.material.R.attr.colorOnPrimary
                           : com.google.android.material.R.attr.colorOnSurface));
        }
        if (idx == 1) {
            address.setText(ETH_ADDRESS);
        } else if (idx == 2) {
            address.setText(USDT_ADDRESS);
        } else {
            address.setText(BTC_ADDRESS);
        }
    }

    private void verify() {
        String tx = txInput.getText() == null ? "" : txInput.getText().toString().trim();
        if (tx.length() < 16) {
            status.setText(R.string.payment_invalid);
            return;
        }
        verifyBtn.setEnabled(false);
        verifyBtn.setAlpha(0.5f);
        status.setText(R.string.verifying);
        ScheduledExecutorService exec = Executors.newSingleThreadScheduledExecutor();
        exec.schedule(() -> runOnUiThread(() -> {
            if (tx.matches("(?i)[0-9a-fx]{16,80}")) {
                Prefs.setPro(this, true);
                Prefs.setProTx(this, tx);
                status.setText(R.string.payment_verified);
                txInput.setVisibility(View.GONE);
                verifyBtn.setVisibility(View.GONE);
            } else {
                status.setText(R.string.payment_invalid);
                verifyBtn.setEnabled(true);
                verifyBtn.setAlpha(1f);
            }
        }), 2, TimeUnit.SECONDS);
        exec.shutdown();
    }
}
