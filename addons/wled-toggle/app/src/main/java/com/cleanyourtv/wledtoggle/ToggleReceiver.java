package com.cleanyourtv.wledtoggle;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Handler;
import android.os.Looper;
import android.widget.Toast;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Runs the WLED HTTP toggle asynchronously without keeping any Activity or popup window open.
 */
public final class ToggleReceiver extends BroadcastReceiver {
    static final String ACTION_TOGGLE = "com.cleanyourtv.wledtoggle.ACTION_TOGGLE";
    private static final ExecutorService IO = Executors.newSingleThreadExecutor();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    @Override
    public void onReceive(Context context, Intent intent) {
        if (!ACTION_TOGGLE.equals(intent.getAction())) return;
        Config.importPushed(context);
        Config config = Config.load(context);
        if (!config.complete()) return;

        final Context appContext = context.getApplicationContext();
        final PendingResult pending = goAsync();
        IO.execute(() -> {
            try {
                WledClient.Result result = WledClient.toggle(config.url);
                if (result.ok) {
                    Config.savePowerState(appContext, result.on);
                } else {
                    MAIN.post(() -> Toast.makeText(
                            appContext,
                            appContext.getString(R.string.toast_offline, WledClient.displayHost(config.url)),
                            Toast.LENGTH_SHORT
                    ).show());
                }
            } finally {
                pending.finish();
            }
        });
    }
}
