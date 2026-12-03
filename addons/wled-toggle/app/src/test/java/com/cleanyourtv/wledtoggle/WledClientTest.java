package com.cleanyourtv.wledtoggle;

import org.junit.Test;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class WledClientTest {
    @Test
    public void normalizeUrlHandlesCommonInputs() {
        assertEquals("http://192.168.1.50", WledClient.normalizeUrl("192.168.1.50"));
        assertEquals("http://192.168.1.50", WledClient.normalizeUrl(" http://192.168.1.50/ "));
        assertEquals("http://192.168.1.50:8080", WledClient.normalizeUrl("192.168.1.50:8080/json/state"));
        assertEquals("http://wled-tv.local", WledClient.normalizeUrl("wled-tv.local/json"));
        assertEquals("", WledClient.normalizeUrl(""));
        assertEquals("", WledClient.normalizeUrl("ftp://192.168.1.50"));
    }

    @Test
    public void togglePostsJsonStateAndParsesResponse() throws Exception {
        AtomicBoolean isOn = new AtomicBoolean(false);
        AtomicReference<String> receivedBody = new AtomicReference<>("");
        try (ServerSocket server = new ServerSocket(0, 5, InetAddress.getByName("127.0.0.1"))) {
            Thread t = serve(server, 2, (method, body) -> {
                if ("POST".equals(method)) {
                    receivedBody.set(body);
                    isOn.set(!isOn.get());
                }
                return "{\"on\":" + isOn.get() + ",\"bri\":128}";
            });
            String baseUrl = "http://127.0.0.1:" + server.getLocalPort();
            WledClient.Result first = WledClient.toggle(baseUrl);
            assertTrue(first.ok);
            assertTrue(first.on);
            assertEquals(50, first.brightnessPercent);
            assertTrue(receivedBody.get().contains("\"on\":\"t\""));

            WledClient.Result second = WledClient.toggle(baseUrl);
            assertTrue(second.ok);
            assertFalse(second.on);
            t.join(2000);
        }
    }

    @Test
    public void toggleFallsBackToGetWhenPostReturnsSuccessOnly() throws Exception {
        try (ServerSocket server = new ServerSocket(0, 5, InetAddress.getByName("127.0.0.1"))) {
            Thread t = serve(server, 2, (method, body) ->
                    "POST".equals(method) ? "{\"success\":true}" : "{\"on\":true,\"bri\":255}");
            String baseUrl = "http://127.0.0.1:" + server.getLocalPort();
            WledClient.Result res = WledClient.toggle(baseUrl);
            assertTrue(res.ok);
            assertTrue(res.on);
            assertEquals(100, res.brightnessPercent);
            t.join(2000);
        }
    }

    private interface Handler {
        String handle(String method, String body);
    }

    private static Thread serve(ServerSocket server, int count, Handler handler) {
        Thread thread = new Thread(() -> {
            for (int i = 0; i < count; i++) {
                try (Socket sock = server.accept()) {
                    BufferedReader reader = new BufferedReader(new InputStreamReader(sock.getInputStream(), StandardCharsets.UTF_8));
                    String requestLine = reader.readLine();
                    if (requestLine == null) continue;
                    String method = requestLine.split(" ")[0];
                    int contentLength = 0;
                    String line;
                    while ((line = reader.readLine()) != null && !line.isEmpty()) {
                        if (line.toLowerCase().startsWith("content-length:")) {
                            contentLength = Integer.parseInt(line.substring("content-length:".length()).trim());
                        }
                    }
                    char[] buf = new char[contentLength];
                    int read = 0;
                    while (read < contentLength) {
                        int n = reader.read(buf, read, contentLength - read);
                        if (n < 0) break;
                        read += n;
                    }
                    String resp = handler.handle(method, new String(buf, 0, read));
                    byte[] bytes = resp.getBytes(StandardCharsets.UTF_8);
                    String headers = "HTTP/1.1 200 OK\r\nContent-Type: application/json\r\nContent-Length: "
                            + bytes.length + "\r\nConnection: close\r\n\r\n";
                    OutputStream out = sock.getOutputStream();
                    out.write(headers.getBytes(StandardCharsets.US_ASCII));
                    out.write(bytes);
                    out.flush();
                } catch (IOException ignored) {
                    return;
                }
            }
        });
        thread.setDaemon(true);
        thread.start();
        return thread;
    }
}
