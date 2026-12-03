package com.cleanyourtv.wledtoggle;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.Bundle;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Read-only state provider for the launcher's top-bar icon (`configured`, `on`).
 * Calling "refresh" triggers a background WLED state fetch and notifies observers on completion.
 */
public final class StateProvider extends ContentProvider {
    static final String AUTHORITY = "com.cleanyourtv.wledtoggle.state";
    static final Uri URI = Uri.parse("content://" + AUTHORITY + "/state");
    private static final ExecutorService IO = Executors.newSingleThreadExecutor();
    private static final AtomicBoolean REFRESHING = new AtomicBoolean(false);

    @Override
    public boolean onCreate() {
        return true;
    }

    @Override
    public Cursor query(Uri uri, String[] projection, String selection, String[] selectionArgs, String sortOrder) {
        Context context = getContext();
        MatrixCursor cursor = new MatrixCursor(new String[]{"configured", "on"}, 1);
        if (context == null) return cursor;
        Config config = Config.load(context);
        cursor.addRow(new Object[]{config.complete() ? 1 : 0, config.lastOn ? 1 : 0});
        return cursor;
    }

    @Override
    public Bundle call(String method, String arg, Bundle extras) {
        Context context = getContext();
        if (context == null || !"refresh".equals(method)) return null;
        Config config = Config.load(context);
        if (!config.complete() || !REFRESHING.compareAndSet(false, true)) return null;
        final Context appContext = context.getApplicationContext();
        IO.execute(() -> {
            try {
                WledClient.Result res = WledClient.fetchState(config.url);
                if (res.ok) {
                    Config.savePowerState(appContext, res.on);
                }
            } finally {
                REFRESHING.set(false);
            }
        });
        return null;
    }

    @Override public String getType(Uri uri) { return "vnd.android.cursor.item/vnd.cleanyourtv.wledtoggle.state"; }
    @Override public Uri insert(Uri uri, ContentValues values) { return null; }
    @Override public int update(Uri uri, ContentValues values, String selection, String[] selectionArgs) { return 0; }
    @Override public int delete(Uri uri, String selection, String[] selectionArgs) { return 0; }
}
