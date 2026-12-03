package com.cleanyourtv.wledtoggle;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

/**
 * Minimal HTTP JSON client for a WLED controller on the local network.
 */
final class WledClient {
    static final int TIMEOUT_MS = 2500;
    private static final String TOGGLE_PAYLOAD = "{\"on\":\"t\",\"v\":true}";

    static final class Result {
        final boolean ok;
        final boolean on;
        final int brightnessPercent;
        final String error;

        Result(boolean ok, boolean on, int brightnessPercent, String error) {
            this.ok = ok;
            this.on = on;
            this.brightnessPercent = brightnessPercent;
            this.error = error;
        }

        static Result success(boolean on, int brightnessPercent) {
            return new Result(true, on, brightnessPercent, "");
        }

        static Result failure(String error) {
            return new Result(false, false, -1, error == null ? "Request failed" : error);
        }
    }

    private WledClient() {}

    /**
     * Normalizes user input such as "192.168.1.50", "wled.local/", or "http://192.168.1.50/json/state"
     * into "http://host[:port]". Returns "" if invalid.
     */
    static String normalizeUrl(String raw) {
        if (raw == null) return "";
        String trimmed = raw.trim();
        if (trimmed.isEmpty()) return "";
        if (!trimmed.contains("://")) {
            trimmed = "http://" + trimmed;
        }
        try {
            URI uri = URI.create(trimmed);
            String scheme = uri.getScheme();
            String host = uri.getHost();
            if (scheme == null || host == null || host.isEmpty()) return "";
            scheme = scheme.toLowerCase(Locale.US);
            if (!"http".equals(scheme) && !"https".equals(scheme)) return "";
            String path = uri.getPath();
            if (path == null) path = "";
            path = path.replaceAll("/+$", "");
            if (path.endsWith("/json/state")) {
                path = path.substring(0, path.length() - "/json/state".length());
            } else if (path.endsWith("/json")) {
                path = path.substring(0, path.length() - "/json".length());
            }
            int port = uri.getPort();
            StringBuilder out = new StringBuilder(scheme).append("://").append(host);
            if (port > 0) out.append(':').append(port);
            if (!path.isEmpty()) out.append(path);
            return out.toString();
        } catch (IllegalArgumentException e) {
            return "";
        }
    }

    static String displayHost(String baseUrl) {
        if (baseUrl == null || baseUrl.isEmpty()) return "";
        try {
            URI uri = URI.create(baseUrl);
            String host = uri.getHost();
            if (host == null) return baseUrl;
            return uri.getPort() > 0 ? host + ":" + uri.getPort() : host;
        } catch (IllegalArgumentException e) {
            return baseUrl;
        }
    }

    static Result toggle(String baseUrl) {
        String normalized = normalizeUrl(baseUrl);
        if (normalized.isEmpty()) return Result.failure("Invalid WLED address");
        try {
            Response post = request(normalized + "/json/state", "POST", TOGGLE_PAYLOAD);
            if (post.code < 200 || post.code >= 300) {
                return Result.failure("HTTP " + post.code);
            }
            Result parsed = parseState(post.body);
            if (parsed.ok) return parsed;
            return fetchState(normalized);
        } catch (IOException e) {
            return Result.failure(describeIoError(e));
        }
    }

    static Result fetchState(String baseUrl) {
        String normalized = normalizeUrl(baseUrl);
        if (normalized.isEmpty()) return Result.failure("Invalid WLED address");
        try {
            Response get = request(normalized + "/json/state", "GET", null);
            if (get.code < 200 || get.code >= 300) {
                return Result.failure("HTTP " + get.code);
            }
            return parseState(get.body);
        } catch (IOException e) {
            return Result.failure(describeIoError(e));
        }
    }

    static Result parseState(String jsonBody) {
        if (jsonBody == null || jsonBody.trim().isEmpty()) {
            return Result.failure("Empty response from WLED");
        }
        try {
            JSONObject obj = new JSONObject(jsonBody);
            if (!obj.has("on")) {
                return Result.failure("State missing power field");
            }
            boolean on = obj.optBoolean("on", false);
            int briPct = -1;
            if (obj.has("bri") && !obj.isNull("bri")) {
                int bri = Math.max(0, Math.min(255, obj.optInt("bri", 0)));
                briPct = Math.round((bri * 100f) / 255f);
            }
            return Result.success(on, briPct);
        } catch (JSONException e) {
            return Result.failure("Unexpected WLED response");
        }
    }

    private static String describeIoError(IOException e) {
        String msg = e.getMessage();
        if (msg == null || msg.trim().isEmpty()) return e.getClass().getSimpleName();
        return msg;
    }

    private static final class Response {
        final int code;
        final String body;

        Response(int code, String body) {
            this.code = code;
            this.body = body;
        }
    }

    private static Response request(String endpoint, String method, String jsonBody) throws IOException {
        HttpURLConnection conn = (HttpURLConnection) new URL(endpoint).openConnection();
        conn.setConnectTimeout(TIMEOUT_MS);
        conn.setReadTimeout(TIMEOUT_MS);
        conn.setRequestMethod(method);
        conn.setUseCaches(false);
        conn.setRequestProperty("Accept", "application/json");
        try {
            if (jsonBody != null) {
                byte[] bytes = jsonBody.getBytes(StandardCharsets.UTF_8);
                conn.setDoOutput(true);
                conn.setRequestProperty("Content-Type", "application/json; charset=utf-8");
                conn.setFixedLengthStreamingMode(bytes.length);
                try (OutputStream out = conn.getOutputStream()) {
                    out.write(bytes);
                }
            }
            int code = conn.getResponseCode();
            InputStream stream = code >= 400 ? conn.getErrorStream() : conn.getInputStream();
            String body = readStream(stream);
            return new Response(code, body);
        } finally {
            conn.disconnect();
        }
    }

    private static String readStream(InputStream stream) throws IOException {
        if (stream == null) return "";
        StringBuilder sb = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                sb.append(line);
                if (sb.length() > 16384) break;
            }
        }
        return sb.toString();
    }
}
