// Copyright (C) Dittobuffer Contributors
// Copyright (C) chucny
// Copyright (C) gekkedavi
//
// This file is part of Dittobuffer. It is distributed under the GNU General
// Public License v3.0 (see LICENSE). The copyright notices in this file must
// be preserved in all copies, forks, and derivative works. Removing or
// altering these notices violates the license and copyright law.

package org.dittobuffer.mobile;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;

import androidx.core.content.FileProvider;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.function.Consumer;

/**
 * Installs the patched game client. The APK is no longer bundled (it is ~190 MB
 * and forced every release to be an XAPK); the operator imports it once and the
 * copy lives in app-scoped external storage.
 */
public final class ClientKit {
    private static final String ASSET = "client/dittobuffer-family.apk";
    private static final String IMPORTED = "dittobuffer-client.apk";
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private ClientKit() {}

    public static boolean installed(Context context) {
        try {
            context.getPackageManager().getPackageInfo(MainActivity.GAME_PACKAGE, 0);
            return true;
        } catch (Exception missing) {
            return false;
        }
    }

    /** True for older builds that still carry the client inside the APK. */
    public static boolean bundled(Context context) {
        try (InputStream ignored = context.getAssets().open(ASSET)) {
            return true;
        } catch (IOException missing) {
            return false;
        }
    }

    /** Installs the legacy bundled asset, or the previously imported APK. */
    public static void install(Context context, Consumer<String> status) {
        final Context app = context.getApplicationContext();
        new Thread(() -> {
            try {
                File apk;
                if (bundled(app)) {
                    apk = copyAsset(app);
                } else {
                    apk = importedFile(app);
                }
                if (!apk.isFile()) {
                    post(status, "No client yet — tap Import client APK.");
                    return;
                }
                openInstaller(app, apk, status);
            } catch (Throwable error) {
                post(status, "Client install failed: " + error);
            }
        }, "client-install").start();
    }

    /** Copies the picked APK, checks its package, then opens the installer. */
    public static void installFromUri(Context context, Uri uri, Consumer<String> status) {
        final Context app = context.getApplicationContext();
        new Thread(() -> {
            File temporary = null;
            try {
                File dir = clientDir(app);
                if (!dir.isDirectory() && !dir.mkdirs()) throw new IOException("cannot create " + dir);
                temporary = new File(dir, IMPORTED + ".part");
                //noinspection ResultOfMethodCallIgnored
                temporary.delete();
                long copied;
                try (InputStream in = app.getContentResolver().openInputStream(uri);
                     OutputStream out = new FileOutputStream(temporary)) {
                    if (in == null) throw new IOException("cannot read the picked file");
                    byte[] buffer = new byte[1 << 20];
                    int count;
                    copied = 0;
                    while ((count = in.read(buffer)) != -1) {
                        out.write(buffer, 0, count);
                        copied += count;
                    }
                }
                if (copied < 1024) throw new IOException("the picked file is empty");
                String problem = validate(app, temporary);
                if (problem != null) {
                    //noinspection ResultOfMethodCallIgnored
                    temporary.delete();
                    post(status, "Client not installed — " + problem);
                    return;
                }
                File apk = importedFile(app);
                //noinspection ResultOfMethodCallIgnored
                apk.delete();
                if (!temporary.renameTo(apk)) throw new IOException("cannot keep " + apk);
                temporary = null;
                openInstaller(app, apk, status);
            } catch (Throwable error) {
                post(status, "Client import failed: " + error);
            } finally {
                if (temporary != null) {
                    //noinspection ResultOfMethodCallIgnored
                    temporary.delete();
                }
            }
        }, "client-import").start();
    }

    private static String validate(Context context, File apk) {
        PackageInfo info = context.getPackageManager()
                .getPackageArchiveInfo(apk.getAbsolutePath(), 0);
        if (info == null) return "that file is not an Android APK.";
        if (!MainActivity.GAME_PACKAGE.equals(info.packageName)) {
            return "that APK is " + info.packageName + ", expected "
                    + MainActivity.GAME_PACKAGE + ".";
        }
        return null;
    }

    private static void openInstaller(Context context, File apk, Consumer<String> status) {
        MAIN.post(() -> {
            try {
                status.accept("Opening the system installer…");
                Uri uri = FileProvider.getUriForFile(context,
                        context.getPackageName() + ".files", apk);
                Intent intent = new Intent(Intent.ACTION_VIEW)
                        .setDataAndType(uri, "application/vnd.android.package-archive")
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
                                | Intent.FLAG_ACTIVITY_NEW_TASK);
                context.startActivity(intent);
            } catch (Throwable error) {
                status.accept("Client install failed: " + error);
            }
        });
    }

    private static void post(Consumer<String> status, String text) {
        MAIN.post(() -> status.accept(text));
    }

    private static File clientDir(Context context) {
        File base = context.getExternalFilesDir(null);
        if (base != null) return new File(base, "client-import");
        // Cache/client is declared in file_paths.xml and also used by the
        // legacy bundled-asset extraction.
        return new File(context.getCacheDir(), "client");
    }

    private static File importedFile(Context context) {
        return new File(clientDir(context), IMPORTED);
    }

    private static File copyAsset(Context context) throws IOException {
        File dir = new File(context.getCacheDir(), "client");
        if (!dir.isDirectory() && !dir.mkdirs()) throw new IOException("cannot create " + dir);
        File apk = new File(dir, IMPORTED);
        File marker = new File(dir, ".ready");
        if (apk.isFile() && marker.isFile() && apk.length() > 0) return apk;
        try (InputStream in = context.getAssets().open(ASSET);
             OutputStream out = new FileOutputStream(apk)) {
            byte[] buffer = new byte[1 << 20];
            int count;
            while ((count = in.read(buffer)) != -1) out.write(buffer, 0, count);
        }
        //noinspection ResultOfMethodCallIgnored
        marker.createNewFile();
        return apk;
    }
}
