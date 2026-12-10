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
import android.os.Handler;
import android.os.Looper;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

/** Background probes for ports, health JSON and the asset payload. */
public final class Status {
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private static final ExecutorService POOL = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "dittobuffer-probe");
        t.setDaemon(true);
        return t;
    });

    public boolean game;
    public boolean admin;
    public boolean map;
    public String health = "";
    public String payload = "";

    public static void probe(Context context, Consumer<Status> callback) {
        final Context app = context.getApplicationContext();
        POOL.execute(() -> {
            Status status = new Status();
            status.game = port(ServerRuntime.GAME_PORT);
            status.admin = port(ServerRuntime.ADMIN_PORT);
            status.map = port(ServerRuntime.MAP_PORT);
            status.health = http("http://127.0.0.1:" + ServerRuntime.GAME_PORT + "/health");
            status.payload = payload(context);
            // Every caller touches views, so always deliver on the main thread.
            MAIN.post(() -> callback.accept(status));
        });
    }

    public static String fetch(String url, int timeoutMs) {
        try {
            HttpURLConnection connection = (HttpURLConnection) new URL(url).openConnection();
            connection.setConnectTimeout(timeoutMs);
            connection.setReadTimeout(timeoutMs);
            connection.setRequestMethod("GET");
            int code = connection.getResponseCode();
            InputStream stream = code >= 400 ? connection.getErrorStream() : connection.getInputStream();
            String body = stream == null ? "" : read(stream);
            connection.disconnect();
            return "HTTP " + code + (body.isEmpty() ? "" : "\n" + body);
        } catch (Exception error) {
            return error.getClass().getSimpleName() + ": " + error.getMessage();
        }
    }

    private static String http(String url) {
        return fetch(url, 1500);
    }

    private static boolean port(int port) {
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress("127.0.0.1", port), 350);
            return true;
        } catch (Exception error) {
            return false;
        }
    }

    private static String read(InputStream stream) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int count;
        while ((count = stream.read(buffer)) != -1) {
            out.write(buffer, 0, count);
            if (out.size() > 65536) break;
        }
        return out.toString("UTF-8");
    }

    public static String payload(Context context) {
        return PayloadImport.status(context);
    }

    public static String oneLine(String body) {
        return body.replace('\n', ' ').replace('\r', ' ').trim();
    }

    public static byte[] bytes(String text) {
        return text.getBytes(StandardCharsets.UTF_8);
    }
}
