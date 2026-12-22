package ru.nekovia.tv;

import org.json.JSONObject;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;

final class RemoteHttp {
    static String origin(String raw) throws Exception {
        HaClient.endpoint(raw);
        URI uri = new URI(raw.trim());
        String scheme=uri.getScheme().toLowerCase(java.util.Locale.ROOT);
        String host=uri.getHost().toLowerCase(java.util.Locale.ROOT);
        int port=uri.getPort();
        if(port==0||port>65535||host.length()>230)throw new IOException("Недопустимый адрес");
        return scheme+"://"+host+(port>0&&port!=("https".equals(scheme)?443:80)?":"+port:"");
    }

    static HttpURLConnection open(String origin, String path, String token) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(origin(origin) + path).openConnection();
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

    static JSONObject json(String origin, String path, String token, String payload, String contentType) throws Exception {
        HttpURLConnection c = open(origin, path, token);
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
        } finally { c.disconnect(); }
    }
}
