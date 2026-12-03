package com.cleanyourtv.wledtoggle;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONObject;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

/**
 * Local settings and last known power state for WLED Toggle, kept in private SharedPreferences.
 */
final class Config {
    static final String PUSHED = "config.json";
    static final int[] DELAY_CHOICES = {2, 3, 5, 0};
    static final int DEFAULT_DELAY_SECONDS = 2;

    final String url;
    final int autoCloseSeconds;
    final boolean lastOn;

    Config(String url, int autoCloseSeconds, boolean lastOn) {
        this.url = url == null ? "" : url;
        this.autoCloseSeconds = sanitizeDelay(autoCloseSeconds);
        this.lastOn = lastOn;
    }

    boolean complete() {
        return !url.isEmpty();
    }

    static int sanitizeDelay(int seconds) {
        for (int choice : DELAY_CHOICES) {
            if (choice == seconds) return seconds;
        }
        return DEFAULT_DELAY_SECONDS;
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences("wled_toggle", Context.MODE_PRIVATE);
    }

    static Config load(Context context) {
        SharedPreferences p = prefs(context);
        return new Config(
                p.getString("url", ""),
                p.getInt("auto_close_seconds", DEFAULT_DELAY_SECONDS),
                p.getBoolean("last_on", false)
        );
    }

    static void save(Context context, String rawUrl, int autoCloseSeconds) {
        String normalized = WledClient.normalizeUrl(rawUrl);
        prefs(context).edit()
                .putString("url", normalized)
                .putInt("auto_close_seconds", sanitizeDelay(autoCloseSeconds))
                .apply();
    }

    static void savePowerState(Context context, boolean on) {
        prefs(context).edit().putBoolean("last_on", on).apply();
        context.getContentResolver().notifyChange(StateProvider.URI, null);
    }

    static boolean importPushed(Context context) {
        File dir = context.getExternalFilesDir(null);
        File file = dir == null ? null : new File(dir, PUSHED);
        if (file == null || !file.isFile()) return false;
        try {
            String raw = new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
            JSONObject obj = new JSONObject(raw);
            SharedPreferences.Editor editor = prefs(context).edit();
            if (obj.has("url")) {
                String normalized = WledClient.normalizeUrl(obj.optString("url", ""));
                if (!normalized.isEmpty()) editor.putString("url", normalized);
            }
            if (obj.has("auto_close_seconds")) {
                editor.putInt("auto_close_seconds", sanitizeDelay(obj.optInt("auto_close_seconds", DEFAULT_DELAY_SECONDS)));
            }
            editor.apply();
            return true;
        } catch (Exception ignored) {
            return false;
        } finally {
            //noinspection ResultOfMethodCallIgnored
            file.delete();
        }
    }
}
