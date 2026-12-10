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
import android.database.Cursor;
import android.net.Uri;
import android.provider.OpenableColumns;
import android.util.Log;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.function.Consumer;

/**
 * Imports the standalone {@code payload.zip} through the system file picker.
 *
 * The APK itself only carries the server bootstrap (a few MiB); the multi-GiB
 * asset tree is a separate download the operator selects once. The import
 * streams straight from the picked document into the server root, so the phone
 * never needs a second copy of the archive.
 */
public final class PayloadImport {
    /** Written only after a complete extraction. */
    public static final String MARKER = "payload.version";
    /** Prefix "3" keeps the historical on-device payload contract. */
    public static final String VERSION = "3-import";
    private static final long SPARE_BYTES = 256L << 20;
    private static final long REPORT_BYTES = 32L << 20;

    private static volatile boolean running;
    private static volatile long readBytes;
    private static volatile long totalBytes = -1;
    private static volatile String lastEntry = "";
    private static volatile String error = "";

    private PayloadImport() {}

    public static boolean isRunning() {
        return running;
    }

    public static long readBytes() {
        return readBytes;
    }

    public static long totalBytes() {
        return totalBytes;
    }

    public static boolean ready(Context context) {
        return ready(ServerRuntime.root(context));
    }

    static boolean ready(File root) {
        String version = read(new File(root, MARKER));
        return version.startsWith("3")
                && new File(root, "assets/pokemon/bundles").isDirectory()
                && new File(root, "builds/m109-official-pokemon-cache").isDirectory()
                && new File(root, "builds/m113-reviewed-assets.json").isFile()
                && new File(root, "builds/m10-avatar-assets.json").isFile();
    }

    /** One line for Home and the server-status probe. */
    public static String status(Context context) {
        if (running) {
            String progress = totalBytes > 0
                    ? gb(readBytes) + " of " + gb(totalBytes)
                    + " (" + Math.min(100, readBytes * 100 / totalBytes) + "%)"
                    : gb(readBytes);
            return "Importing payload… " + progress;
        }
        if (!error.isEmpty()) return "Payload import failed: " + error;
        if (ready(context)) {
            return "Payload ready — assets, recovered builds, map extract and client cache installed";
        }
        return "Payload not imported — tap Import payload.zip";
    }

    static void fail(Throwable failure) {
        error = String.valueOf(failure);
        Log.w("DittobufferMobile", "payload import failed", failure);
    }

    /** Streams {@code uri} into the server root. Runs on a background thread. */
    public static void run(Context context, Uri uri, Consumer<String> notify) throws Exception {
        if (running) throw new IllegalStateException("an import is already running");
        File root = ServerRuntime.ensureRoot(context);
        long size = size(context, uri);
        long usable = root.getUsableSpace();
        if (size > 0 && usable > 0 && usable < size + SPARE_BYTES) {
            throw new IOException("not enough free space: " + gb(usable) + " available, "
                    + gb(size) + " archive needs " + gb(size + SPARE_BYTES));
        }
        running = true;
        error = "";
        totalBytes = size;
        readBytes = 0;
        lastEntry = "";
        final long[] lastNotify = {0};
        try (InputStream in = context.getContentResolver().openInputStream(uri)) {
            if (in == null) throw new IOException("cannot read " + uri);
            long files = PayloadZip.extract(in, root, (bytes, entry) -> {
                readBytes = bytes;
                lastEntry = entry;
                long now = System.currentTimeMillis();
                if (notify != null && now - lastNotify[0] >= 1500) {
                    lastNotify[0] = now;
                    notify.accept(status(context));
                }
            });
            // A picked non-zip yields zero entries; also catch a truncated or
            // unrelated archive before it is recorded as a completed import.
            if (files == 0
                    || !new File(root, "assets/pokemon/bundles").isDirectory()
                    || !new File(root, "builds/m113-reviewed-assets.json").isFile()
                    || !new File(root, "data/maps/osm.xml").isFile()) {
                throw new IOException("payload.zip is missing the expected assets ("
                        + files + " files extracted)");
            }
            // The payload also carries config/. The freshly installed APK's
            // bootstrap is authoritative, so re-extract it after the assets.
            Bootstrap.ensureServer(context, root);
            write(new File(root, MARKER), VERSION);
            if (notify != null) notify.accept("Payload imported — ready to start the server");
        } finally {
            running = false;
        }
    }

    private static long size(Context context, Uri uri) {
        try (Cursor cursor = context.getContentResolver().query(uri,
                new String[]{OpenableColumns.SIZE}, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                int column = cursor.getColumnIndex(OpenableColumns.SIZE);
                if (column >= 0 && !cursor.isNull(column)) return cursor.getLong(column);
            }
        } catch (Exception ignored) {
            // Some providers do not publish a size; the extraction still works.
        }
        return -1;
    }

    private static void write(File file, String value) throws IOException {
        try (OutputStream out = new FileOutputStream(file)) {
            out.write(value.getBytes(StandardCharsets.UTF_8));
        }
    }

    private static String read(File file) {
        try {
            return new String(java.nio.file.Files.readAllBytes(file.toPath()),
                    StandardCharsets.UTF_8).trim();
        } catch (Exception missing) {
            return "";
        }
    }

    private static String gb(long bytes) {
        return String.format(java.util.Locale.US, "%.1f GB", bytes / 1073741824.0);
    }
}
