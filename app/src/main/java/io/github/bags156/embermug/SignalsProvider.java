package io.github.bags156.embermug;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

import java.security.MessageDigest;
import java.util.Locale;

import io.github.bags156.embermug.core.MugSignal;
import io.github.bags156.embermug.core.MugState;

/**
 * Shares the mug's temperature with your launcher's "Your apps" block while it's connected, and
 * lets it turn the heater off. Only the launcher can read it, checked by package and signing key.
 * Contract: https://github.com/bags156/Launcher/blob/main/docs/signals.md
 */
public final class SignalsProvider extends ContentProvider {

    private static final String[] COLUMNS = {"id", "title", "value", "detail", "state", "progress", "action", "updated"};
    static final String LAUNCHER_PACKAGE = "dev.bags156.launcher";
    /** SHA-256 of the launcher's signing certificate (its open release key). */
    static final String LAUNCHER_CERT_SHA256 = "ae894c0cd278367179951167c2ac022e83fe1be3b76427b9867e038b45199259";
    /** Temperature readings come every few seconds; the launcher hears about them at most this often. */
    private static final long NOTIFY_EVERY_MS = 5_000;

    private static volatile MugState latest;
    private static volatile long latestAt;
    private static long lastNotifiedAt;
    private static boolean notifyPending;
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    static Uri uri(Context context) {
        return Uri.parse("content://" + context.getPackageName() + ".signals/signals");
    }

    /** Called by the service with each new state (main thread). */
    static void publish(Context context, MugState state) {
        MugState before = latest;
        latest = state;
        latestAt = System.currentTimeMillis();
        boolean linkChanged = before == null || before.link != state.link;
        long now = SystemClock.elapsedRealtime();
        if (linkChanged || now - lastNotifiedAt >= NOTIFY_EVERY_MS) {
            notifyNow(context);
        } else if (!notifyPending) {
            notifyPending = true;
            MAIN.postDelayed(() -> notifyNow(context), NOTIFY_EVERY_MS - (now - lastNotifiedAt));
        }
    }

    private static void notifyNow(Context context) {
        notifyPending = false;
        lastNotifiedAt = SystemClock.elapsedRealtime();
        try {
            context.getApplicationContext().getContentResolver().notifyChange(uri(context), null);
        } catch (RuntimeException ignored) {
            // The launcher reads again on its own every 30 seconds while it's visible.
        }
    }

    @Override
    public boolean onCreate() {
        return true;
    }

    @Override
    public Cursor query(Uri uri, String[] projection, String selection, String[] selectionArgs, String sortOrder) {
        MatrixCursor cursor = new MatrixCursor(COLUMNS);
        Context context = getContext();
        if (context == null || !isLauncher(context, getCallingPackage())) {
            return cursor;
        }
        MugSignal s = MugSignal.of(latest, new AppSettings(context).unit());
        if (s != null) {
            cursor.addRow(new Object[] {MugSignal.ID, MugSignal.TITLE, s.value, s.detail, s.state, s.progress, s.action, latestAt});
        }
        return cursor;
    }

    @Override
    public Bundle call(String method, String arg, Bundle extras) {
        Context context = getContext();
        if (context == null || !isLauncher(context, getCallingPackage())) {
            return null;
        }
        Bundle reply = new Bundle();
        MugSignal s = MugSignal.of(latest, new AppSettings(context).unit());
        if (!"action".equals(method) || !MugSignal.ID.equals(arg) || s == null || s.action == null) {
            reply.putBoolean("ok", false);
            reply.putString("message", "The mug isn't heating");
            return reply;
        }
        try {
            // The service is running (the mug is connected), so this goes straight to it.
            context.startService(new Intent(context, EmberService.class).setAction(EmberService.ACTION_HEATER_OFF));
            reply.putBoolean("ok", true);
        } catch (RuntimeException e) {
            reply.putBoolean("ok", false);
            reply.putString("message", "Open Ember Mug to turn the heater off");
        }
        return reply;
    }

    static boolean isLauncher(Context context, String caller) {
        if (!LAUNCHER_PACKAGE.equals(caller)) {
            return false;
        }
        try {
            PackageManager pm = context.getPackageManager();
            Signature[] signers;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                PackageInfo info = pm.getPackageInfo(caller, PackageManager.GET_SIGNING_CERTIFICATES);
                signers = info.signingInfo == null ? null : info.signingInfo.getApkContentsSigners();
            } else {
                @SuppressWarnings("deprecation")
                PackageInfo info = pm.getPackageInfo(caller, PackageManager.GET_SIGNATURES);
                signers = info.signatures;
            }
            if (signers == null) {
                return false;
            }
            for (Signature signer : signers) {
                byte[] digest = MessageDigest.getInstance("SHA-256").digest(signer.toByteArray());
                StringBuilder hex = new StringBuilder();
                for (byte b : digest) {
                    hex.append(String.format(Locale.US, "%02x", b));
                }
                if (LAUNCHER_CERT_SHA256.equals(hex.toString())) {
                    return true;
                }
            }
        } catch (Exception ignored) {
            // Not installed, not visible, or no certificate: not the launcher.
        }
        return false;
    }

    @Override
    public String getType(Uri uri) {
        return null;
    }

    @Override
    public Uri insert(Uri uri, ContentValues values) {
        return null;
    }

    @Override
    public int delete(Uri uri, String selection, String[] selectionArgs) {
        return 0;
    }

    @Override
    public int update(Uri uri, ContentValues values, String selection, String[] selectionArgs) {
        return 0;
    }
}
