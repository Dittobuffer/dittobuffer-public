// Copyright (C) Dittobuffer Contributors
// Copyright (C) chucny
// Copyright (C) gekkedavi
//
// This file is part of Dittobuffer. It is distributed under the GNU General
// Public License v3.0 (see LICENSE). The copyright notices in this file must
// be preserved in all copies, forks, and derivative works. Removing or
// altering these notices violates the license and copyright law.

package org.dittobuffer.mobile;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.zip.CRC32;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Streaming extractor for the imported payload archive.
 *
 * Deliberately free of Android imports so the exact code that unpacks
 * {@code payload.zip} on the phone can be compiled and exercised on a desktop
 * JVM. {@link ZipInputStream} only needs the local file headers, so a Zip64
 * archive larger than 4 GiB (the payload is ~8 GiB) needs no special handling.
 */
public final class PayloadZip {
    /** Reports bytes consumed from the source archive, not bytes written. */
    public interface Progress {
        void onProgress(long sourceBytes, String entry);
    }

    private PayloadZip() {}

    /**
     * Extracts every entry below {@code root}. Existing files with identical
     * size and CRC are kept, which makes an interrupted import resumable.
     *
     * @return the number of files written
     */
    public static long extract(InputStream raw, File root, Progress progress) throws IOException {
        if (!root.isDirectory() && !root.mkdirs()) throw new IOException("cannot create " + root);
        final String rootPath = root.getCanonicalPath();
        CountingInputStream source = new CountingInputStream(
                new BufferedInputStream(raw, 1 << 20));
        byte[] buffer = new byte[1 << 20];
        long written = 0;
        long lastReport = 0;
        try (ZipInputStream zip = new ZipInputStream(source)) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                String name = entry.getName();
                // Markers are owned by the app: an archive entry must never
                // make an unfinished import look complete.
                if ("payload.version".equals(name) || "bootstrap.version".equals(name)) continue;
                File target = new File(root, name);
                String path = target.getCanonicalPath();
                if (!path.equals(rootPath) && !path.startsWith(rootPath + File.separator)) {
                    throw new IOException("unsafe zip entry " + name);
                }
                if (entry.isDirectory()) {
                    if (!target.mkdirs() && !target.isDirectory()) throw new IOException("mkdir " + target);
                    continue;
                }
                if (target.isFile() && sameBytes(entry, target)) {
                    if (progress != null && source.count - lastReport >= (32L << 20)) {
                        lastReport = source.count;
                        progress.onProgress(source.count, name);
                    }
                    continue;
                }
                File parent = target.getParentFile();
                if (parent != null && !parent.mkdirs() && !parent.isDirectory()) {
                    throw new IOException("mkdir " + parent);
                }
                try (OutputStream out = new FileOutputStream(target)) {
                    int count;
                    while ((count = zip.read(buffer)) != -1) out.write(buffer, 0, count);
                }
                written++;
                if (progress != null && source.count - lastReport >= (32L << 20)) {
                    lastReport = source.count;
                    progress.onProgress(source.count, name);
                }
            }
        }
        if (progress != null) progress.onProgress(source.count, "");
        return written;
    }

    /** True when the packed entry and the on-device file are byte-identical. */
    private static boolean sameBytes(ZipEntry entry, File target) {
        if (entry.getSize() >= 0 && target.length() != entry.getSize()) return false;
        final long expected = entry.getCrc();
        // With a data descriptor the local header carries neither a real size
        // nor a checksum. Never trust that: rewrite instead of silently
        // keeping a stale file.
        if (entry.getSize() < 0 || expected < 0) return false;
        CRC32 crc = new CRC32();
        try (InputStream in = new FileInputStream(target)) {
            byte[] buffer = new byte[1 << 20];
            int count;
            while ((count = in.read(buffer)) != -1) crc.update(buffer, 0, count);
        } catch (IOException error) {
            return false;
        }
        return crc.getValue() == expected;
    }

    private static final class CountingInputStream extends FilterInputStream {
        long count;

        CountingInputStream(InputStream in) {
            super(in);
        }

        @Override
        public int read() throws IOException {
            int value = super.read();
            if (value != -1) count++;
            return value;
        }

        @Override
        public int read(byte[] buffer, int offset, int length) throws IOException {
            int value = super.read(buffer, offset, length);
            if (value > 0) count += value;
            return value;
        }
    }
}
