package com.bolibazz.support;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

/** Reads a viewer SSE stream on a background thread; each blank-line-terminated frame is queued as one string. */
public class SseListener implements AutoCloseable {

    private final BlockingQueue<String> frames = new LinkedBlockingQueue<>();
    private final InputStream body;

    public SseListener(String url) throws Exception {
        HttpResponse<InputStream> resp = HttpClient.newHttpClient().send(
                HttpRequest.newBuilder(URI.create(url)).header("Accept", "text/event-stream").GET().build(),
                HttpResponse.BodyHandlers.ofInputStream());
        if (resp.statusCode() != 200) {
            throw new IllegalStateException("SSE status " + resp.statusCode());
        }
        body = resp.body();
        Thread t = new Thread(this::pump, "sse-listener");
        t.setDaemon(true);
        t.start();
        awaitMillis("CONNECTED", 5000);
    }

    private void pump() {
        try (BufferedReader r = new BufferedReader(new InputStreamReader(body, StandardCharsets.UTF_8))) {
            StringBuilder frame = new StringBuilder();
            String line;
            while ((line = r.readLine()) != null) {
                if (line.isEmpty()) {
                    frames.add(frame.toString());
                    frame.setLength(0);
                } else {
                    frame.append(line).append('\n');
                }
            }
        } catch (Exception ignored) {
            // closed by the test
        }
    }

    /** Milliseconds until a frame containing {@code text} arrived, or -1 if none within {@code maxMillis}. */
    public long awaitMillis(String text, long maxMillis) throws InterruptedException {
        long start = System.nanoTime();
        long deadline = start + TimeUnit.MILLISECONDS.toNanos(maxMillis);
        while (true) {
            long left = deadline - System.nanoTime();
            if (left <= 0) {
                return -1;
            }
            String f = frames.poll(left, TimeUnit.NANOSECONDS);
            if (f != null && f.contains(text)) {
                return TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start);
            }
        }
    }

    @Override
    public void close() throws Exception {
        body.close();
    }
}
