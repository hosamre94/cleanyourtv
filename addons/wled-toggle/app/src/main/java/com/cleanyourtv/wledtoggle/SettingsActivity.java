package com.cleanyourtv.wledtoggle;

import android.app.Activity;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.KeyEvent;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.TextView;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Settings screen for configuring the WLED ESP32 IP/hostname, opened from Launcher Settings.
 */
public final class SettingsActivity extends Activity {
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService io = Executors.newSingleThreadExecutor();

    private EditText urlInput;
    private TextView statusView;
    private TextView saveBtn;
    private TextView testBtn;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_settings);
        Config.importPushed(this);

        urlInput = findViewById(R.id.urlInput);
        statusView = findViewById(R.id.status);
        saveBtn = findViewById(R.id.saveBtn);
        testBtn = findViewById(R.id.testBtn);
        View backBtn = findViewById(R.id.backBtn);

        Config config = Config.load(this);
        if (config.complete()) {
            urlInput.setText(WledClient.displayHost(config.url));
            urlInput.setSelection(urlInput.getText().length());
            showStatus(getString(R.string.status_saved_address, WledClient.displayHost(config.url)));
        }

        urlInput.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_DONE
                    || (event != null && event.getKeyCode() == KeyEvent.KEYCODE_ENTER
                    && event.getAction() == KeyEvent.ACTION_UP)) {
                hideKeyboard();
                saveBtn.requestFocus();
                return true;
            }
            return false;
        });

        saveBtn.setOnClickListener(v -> saveOnly());
        testBtn.setOnClickListener(v -> saveAndTest());
        backBtn.setOnClickListener(v -> finish());
        urlInput.requestFocus();
    }

    @Override
    protected void onStop() {
        super.onStop();
        if (!isChangingConfigurations()) finish();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        io.shutdownNow();
    }

    private String saveNormalizedUrl() {
        String normalized = WledClient.normalizeUrl(urlInput.getText().toString());
        if (normalized.isEmpty()) {
            showStatus(getString(R.string.note_invalid_url));
            urlInput.requestFocus();
            return "";
        }
        hideKeyboard();
        Config.save(this, normalized, Config.DEFAULT_DELAY_SECONDS);
        return normalized;
    }

    private void saveOnly() {
        String normalized = saveNormalizedUrl();
        if (normalized.isEmpty()) return;
        showStatus(getString(R.string.status_saved_address, WledClient.displayHost(normalized)));
    }

    private void saveAndTest() {
        String normalized = saveNormalizedUrl();
        if (normalized.isEmpty()) return;
        showStatus(getString(R.string.state_toggling));
        io.execute(() -> {
            WledClient.Result result = WledClient.toggle(normalized);
            main.post(() -> {
                if (isFinishing() || isDestroyed()) return;
                String host = WledClient.displayHost(normalized);
                if (!result.ok) {
                    showStatus(getString(R.string.status_offline_detail, host, result.error));
                } else {
                    Config.savePowerState(this, result.on);
                    if (result.on) {
                        showStatus(result.brightnessPercent >= 0
                                ? getString(R.string.status_on_brightness, result.brightnessPercent, host)
                                : getString(R.string.state_on));
                    } else {
                        showStatus(getString(R.string.state_off));
                    }
                }
            });
        });
    }

    private void showStatus(String text) {
        statusView.setText(text);
        statusView.setVisibility(View.VISIBLE);
    }

    private void hideKeyboard() {
        InputMethodManager imm = getSystemService(InputMethodManager.class);
        if (imm != null && urlInput != null) {
            imm.hideSoftInputFromWindow(urlInput.getWindowToken(), 0);
        }
    }
}
