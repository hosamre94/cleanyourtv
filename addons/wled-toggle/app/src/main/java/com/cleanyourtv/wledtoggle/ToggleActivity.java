package com.cleanyourtv.wledtoggle;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.widget.Toast;

/**
 * Invisible launch target for the top-bar button and module card. Immediately dispatches the
 * background toggle and finishes with no popup UI; opens SettingsActivity only if no IP is set.
 */
public final class ToggleActivity extends Activity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Config.importPushed(this);
        Config config = Config.load(this);
        if (!config.complete()) {
            Toast.makeText(this, R.string.toast_setup_required, Toast.LENGTH_SHORT).show();
            startActivity(new Intent(this, SettingsActivity.class));
        } else {
            sendBroadcast(new Intent(this, ToggleReceiver.class)
                    .setAction(ToggleReceiver.ACTION_TOGGLE));
        }
        finish();
        overridePendingTransition(0, 0);
    }
}
