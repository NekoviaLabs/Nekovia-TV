package ru.nekovia.tv;

import org.json.JSONObject;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;

final class RemoteHttp {
    static String origin(String raw) throws Exception {
        return HaOrigin.normalize(raw);
    }

    static HttpURLConnection open(String origin, String path, String token) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(HaOrigin.wire(origin) + path).openConnection(Proxy.NO_PROXY);
        c.setInstanceFollowRedirects(false);
        c.setConnectTimeout(6000);
        c.setReadTimeout(12000);
        c.setUseCaches(false);
        if (!token.isEmpty()) c.setRequestProperty("Authorization", "Bearer " + token);
        return c;
    }

    static final class Status extends IOException {
        private static final long serialVersionUID = 1L;
        final int code;
        Status(int code) { super("HTTP " + code); this.code = code; }
    }

    private static final java.util.concurrent.ScheduledThreadPoolExecutor LIMITS=new java.util.concurrent.ScheduledThreadPoolExecutor(1,r->{Thread t=new Thread(r,"ha-http-deadline");t.setDaemon(true);return t;});
    static{LIMITS.setRemoveOnCancelPolicy(true);LIMITS.setKeepAliveTime(30,java.util.concurrent.TimeUnit.SECONDS);LIMITS.allowCoreThreadTimeOut(true);}
    static java.util.concurrent.ScheduledFuture<?> limit(HttpURLConnection c,long ms){return LIMITS.schedule(c::disconnect,ms,java.util.concurrent.TimeUnit.MILLISECONDS);}
    static JSONObject json(String origin, String path, String token, String payload, String contentType) throws Exception {
        HttpURLConnection c = open(origin, path, token);
        java.util.concurrent.ScheduledFuture<?> limit=limit(c,18000);
        try {
            c.setRequestProperty("Accept", "application/json");
            if (payload != null) {
                byte[] bytes = payload.getBytes(StandardCharsets.UTF_8);
                c.setRequestMethod("POST");
                c.setDoOutput(true);
                c.setRequestProperty("Content-Type", contentType);
                c.setFixedLengthStreamingMode(bytes.length);
                try (OutputStream out = c.getOutputStream()) { out.write(bytes); }
            }
            int code = c.getResponseCode();
            if (code != 200) throw new Status(code);
            try (InputStream in = c.getInputStream(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                byte[] buf = new byte[4096];
                for (int n; (n = in.read(buf)) != -1;) {
                    if (out.size() + n > 32768) throw new IOException("Ответ слишком большой");
                    out.write(buf, 0, n);
                }
                return new JSONObject(new String(out.toByteArray(), StandardCharsets.UTF_8));
            }
        } finally { limit.cancel(false);c.disconnect(); }
    }
}
