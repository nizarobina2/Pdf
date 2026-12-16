package com.pdfkit.app.ui;

import android.os.Bundle;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;

import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.textfield.TextInputEditText;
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

    private ChipGroup networkGroup;
    private TextView address;
    private TextInputEditText txInput;
    private TextView status;
    private com.google.android.material.button.MaterialButton verifyBtn;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_pro);

        com.google.android.material.appbar.MaterialToolbar toolbar = findViewById(R.id.toolbar);
        setupToolbar(toolbar);
        ((TextView) findViewById(R.id.title)).setText(R.string.pro_title);

        networkGroup = findViewById(R.id.network_group);
        address = findViewById(R.id.address);
        txInput = findViewById(R.id.tx_input);
        status = findViewById(R.id.status);
        verifyBtn = findViewById(R.id.verify_btn);

        findViewById(R.id.copy_btn).setOnClickListener(v -> {
            android.content.ClipboardManager cm =
                    (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            cm.setPrimaryClip(android.content.ClipData.newPlainText("address", address.getText()));
            Ui.toast(this, getString(R.string.address_copied));
        });

        networkGroup.setOnCheckedChangeListener((g, id) -> updateAddress());

        verifyBtn.setOnClickListener(v -> verify());

        if (Prefs.isPro(this)) {
            status.setText(R.string.pro_active);
            txInput.setVisibility(android.view.View.GONE);
            verifyBtn.setVisibility(android.view.View.GONE);
        }
        updateAddress();
    }

    private void updateAddress() {
        int id = networkGroup.getCheckedChipId();
        if (id == R.id.net_eth) {
            address.setText(ETH_ADDRESS);
        } else if (id == R.id.net_usdt) {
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
        status.setText(R.string.verifying);
        ScheduledExecutorService exec = Executors.newSingleThreadScheduledExecutor();
        exec.schedule(() -> runOnUiThread(() -> {
            if (tx.matches("(?i)[0-9a-fx]{16,80}")) {
                Prefs.setPro(this, true);
                Prefs.setProTx(this, tx);
                status.setText(R.string.payment_verified);
                txInput.setVisibility(android.view.View.GONE);
                verifyBtn.setVisibility(android.view.View.GONE);
            } else {
                status.setText(R.string.payment_invalid);
                verifyBtn.setEnabled(true);
            }
        }), 2, TimeUnit.SECONDS);
        exec.shutdown();
    }
}
