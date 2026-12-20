# Backend tests: support

Part of the BoliBazz full-source export. Each file below is exact. Recreate with `python docs/rebuild/restore_from_docs.py <folder>` or copy by hand.

| File | Lines |
|---|---|
| `app/src/test/java/com/bolibazz/support/ApiClient.java` | 146 |
| `app/src/test/java/com/bolibazz/support/IntegrationTest.java` | 113 |
| `app/src/test/java/com/bolibazz/support/IntegrationTestNg.java` | 130 |
| `app/src/test/java/com/bolibazz/support/Postgres.java` | 47 |
| `app/src/test/java/com/bolibazz/support/SseListener.java` | 72 |

<!-- FILE: app/src/test/java/com/bolibazz/support/ApiClient.java -->
### `app/src/test/java/com/bolibazz/support/ApiClient.java`
```java
package com.bolibazz.support;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.net.CookieManager;
import java.net.CookiePolicy;
import java.net.HttpCookie;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Optional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** A tiny browser: keeps cookies and sends the XSRF-TOKEN cookie back as the X-XSRF-TOKEN header. */
public class ApiClient {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final String base;
    private final CookieManager cookies = new CookieManager(null, CookiePolicy.ACCEPT_ALL);
    private final HttpClient http;
    private boolean sendCsrf = true;

    public ApiClient(String base) {
        this.base = base;
        this.http = HttpClient.newBuilder().cookieHandler(cookies).build();
    }

    public ApiClient withoutCsrf() {
        this.sendCsrf = false;
        return this;
    }

    public record Response(int status, String body) {

        public JsonNode json() {
            return JSON.readTree(body);
        }

        public Response expect(int expected) {
            assertThat(status).as("HTTP status; body: %s", body).isEqualTo(expected);
            return this;
        }

        public String code() {
            return json().path("code").asString();
        }
    }

    public Response get(String path) {
        return send("GET", path, null);
    }

    public Response post(String path, String body, String... headers) {
        return send("POST", path, body, headers);
    }

    public Response put(String path, String body, String... headers) {
        return send("PUT", path, body, headers);
    }

    public Response patch(String path, String body, String... headers) {
        return send("PATCH", path, body, headers);
    }

    /** Multipart upload of one file field named "file". */
    public Response upload(String method, String path, String filename, byte[] content) {
        return multipart(method, path, java.util.Map.of(), "file", filename, content);
    }

    /**
     * Multipart with text fields and an optional file (module 2's registration form posts both in one request).
     * Pass a null filename/content to send text fields only.
     */
    public Response multipart(String method, String path, java.util.Map<String, String> fields, String fileField,
                              String filename, byte[] content) {
        if (sendCsrf && csrf().isEmpty()) {
            get("/api/v1/auth/me");
        }
        String boundary = "----bb" + System.nanoTime();
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        fields.forEach((name, value) -> out.writeBytes(("--" + boundary + "\r\nContent-Disposition: form-data; name=\""
                + name + "\"\r\n\r\n" + value + "\r\n").getBytes()));
        if (filename != null && content != null) {
            out.writeBytes(("--" + boundary + "\r\nContent-Disposition: form-data; name=\"" + fileField + "\"; filename=\""
                    + filename + "\"\r\nContent-Type: application/octet-stream\r\n\r\n").getBytes());
            out.writeBytes(content);
            out.writeBytes("\r\n".getBytes());
        }
        out.writeBytes(("--" + boundary + "--\r\n").getBytes());
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(base + path))
                .method(method, HttpRequest.BodyPublishers.ofByteArray(out.toByteArray()))
                .header("Content-Type", "multipart/form-data; boundary=" + boundary);
        if (sendCsrf) {
            csrf().ifPresent(t -> b.header("X-XSRF-TOKEN", t));
        }
        return execute(b);
    }

    public byte[] getBytes(String path) {
        try {
            return http.send(HttpRequest.newBuilder(URI.create(base + path)).build(), HttpResponse.BodyHandlers.ofByteArray()).body();
        } catch (IOException | InterruptedException e) {
            throw new RuntimeException(e);
        }
    }

    public Response send(String method, String path, String body, String... headers) {
        if (sendCsrf && !"GET".equals(method) && csrf().isEmpty()) {
            get("/api/v1/auth/me"); // issues the XSRF-TOKEN cookie, as the web app does on load
        }
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(base + path))
                .method(method, body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body))
                .header("Accept", "application/json");
        if (body != null) {
            b.header("Content-Type", "application/json");
        }
        if (sendCsrf) {
            csrf().ifPresent(t -> b.header("X-XSRF-TOKEN", t));
        }
        for (int i = 0; i + 1 < headers.length; i += 2) {
            b.header(headers[i], headers[i + 1]);
        }
        return execute(b);
    }

    private Response execute(HttpRequest.Builder b) {
        try {
            HttpResponse<String> r = http.send(b.build(), HttpResponse.BodyHandlers.ofString());
            return new Response(r.statusCode(), r.body());
        } catch (IOException e) {
            throw new RuntimeException(e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new RuntimeException(e);
        }
    }

    private Optional<String> csrf() {
        return cookies.getCookieStore().getCookies().stream()
                .filter(c -> c.getName().equals("XSRF-TOKEN")).map(HttpCookie::getValue).findFirst();
    }
}
```

<!-- FILE: app/src/test/java/com/bolibazz/support/IntegrationTest.java -->
### `app/src/test/java/com/bolibazz/support/IntegrationTest.java`
```java
package com.bolibazz.support;

import com.bolibazz.shared.FailureRateLimiter;
import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * Base for integration tests: the real app on a random port, a real PostgreSQL, real HTTP with
 * session cookies and CSRF headers. Each test creates its own uniquely named organizers, so tests don't interfere.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "server.servlet.session.cookie.secure=false",
        "BOLIBAZZ_ADMIN_USERNAME=admin",
        "BOLIBAZZ_ADMIN_INITIAL_PASSWORD=admin-initial-pass",
        "bolibazz.export-dir=target/test-exports"
})
public abstract class IntegrationTest {

    public static final String ADMIN_PASSWORD = "steady-umpire-pass-42";

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        EmbeddedPostgres pg = Postgres.forTests();
        registry.add("spring.datasource.url", () -> pg.getJdbcUrl("postgres", "postgres"));
        registry.add("spring.datasource.username", () -> "postgres");
        registry.add("spring.datasource.password", () -> "");
    }

    @Autowired
    protected Environment env;

    @Autowired
    protected JdbcClient jdbc;

    @Autowired
    @Qualifier("viewerCodeLimiter")
    protected FailureRateLimiter viewerLimiter;

    @Autowired
    @Qualifier("signInLimiter")
    protected FailureRateLimiter signInLimiter;

    @BeforeEach
    void resetLimiters() {
        viewerLimiter.reset();
        signInLimiter.reset();
    }

    protected ApiClient anonymous() {
        return new ApiClient("http://localhost:" + env.getProperty("local.server.port"));
    }

    /** Signs in as the bootstrapped platform admin, setting its real password on first use. */
    protected synchronized ApiClient admin() {
        ApiClient c = anonymous();
        ApiClient.Response r = c.post("/api/v1/auth/login", "{\"username\":\"admin\",\"password\":\"" + ADMIN_PASSWORD + "\"}");
        if (r.status() == 200) {
            return c;
        }
        c.post("/api/v1/auth/login", "{\"username\":\"admin\",\"password\":\"admin-initial-pass\"}").expect(200);
        c.post("/api/v1/auth/change-password",
                "{\"currentPassword\":\"admin-initial-pass\",\"newPassword\":\"" + ADMIN_PASSWORD + "\"}").expect(204);
        return c;
    }

    /** Creates an organizer through the admin API, signs in and sets a password: ready to use. */
    protected Organizer newOrganizer(String prefix) {
        String username = (prefix + "-" + UUID.randomUUID().toString().substring(0, 8)).toLowerCase();
        ApiClient.Response created = admin().post("/api/v1/admin/organizers",
                "{\"username\":\"" + username + "\",\"displayName\":\"" + prefix + "\",\"phone\":\"9876543210\"}").expect(201);
        String temp = created.json().get("temporaryPassword").asString();
        ApiClient c = anonymous();
        c.post("/api/v1/auth/login", "{\"username\":\"" + username + "\",\"password\":\"" + temp + "\"}").expect(200);
        String password = "pw-" + UUID.randomUUID();
        c.post("/api/v1/auth/change-password",
                "{\"currentPassword\":\"" + temp + "\",\"newPassword\":\"" + password + "\"}").expect(204);
        return new Organizer(c, username, password, UUID.fromString(created.json().get("id").asString()));
    }

    protected record Organizer(ApiClient api, String username, String password, UUID id) {
    }

    /** Creates a tournament and returns its ID. */
    protected UUID createTournament(ApiClient api, String name) {
        ApiClient.Response r = api.post("/api/v1/tournaments", "{\"name\":\"" + name + "\"}",
                "Idempotency-Key", UUID.randomUUID().toString()).expect(201);
        return UUID.fromString(r.json().get("id").asString());
    }

    /** A solid-colour PNG of the given size. */
    protected static byte[] png(int w, int h) {
        java.awt.image.BufferedImage img = new java.awt.image.BufferedImage(w, h, java.awt.image.BufferedImage.TYPE_INT_RGB);
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        try {
            javax.imageio.ImageIO.write(img, "png", out);
        } catch (java.io.IOException e) {
            throw new RuntimeException(e);
        }
        return out.toByteArray();
    }

    protected String viewerCode(ApiClient api, UUID tid) {
        return api.get("/api/v1/tournaments/" + tid + "/access").expect(200).json().get("viewerCode").asString();
    }
}
```

<!-- FILE: app/src/test/java/com/bolibazz/support/IntegrationTestNg.java -->
### `app/src/test/java/com/bolibazz/support/IntegrationTestNg.java`
```java
package com.bolibazz.support;

import com.bolibazz.shared.FailureRateLimiter;
import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.testng.AbstractTestNGSpringContextTests;
import org.testng.annotations.BeforeMethod;

/**
 * TestNG equivalent of {@link IntegrationTest} (P-38): module 2's new tests run on TestNG, so they extend
 * this instead. Same real app, real PostgreSQL, real HTTP behaviour as module 1's JUnit base class.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "server.servlet.session.cookie.secure=false",
        "BOLIBAZZ_ADMIN_USERNAME=admin",
        "BOLIBAZZ_ADMIN_INITIAL_PASSWORD=admin-initial-pass",
        "bolibazz.export-dir=target/test-exports",
        // Module 2's tests create many organizers/registrations from the same loopback address in one
        // run; the production per-address limits (20/min, 5/min) are too tight for that, so raise them
        // here rather than resetting the limiter before every single HTTP call.
        "bolibazz.auth.max-sign-ins-per-minute=100000",
        "bolibazz.registration.max-submissions-per-minute=100000"
})
public abstract class IntegrationTestNg extends AbstractTestNGSpringContextTests {

    public static final String ADMIN_PASSWORD = "steady-umpire-pass-42";

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        EmbeddedPostgres pg = Postgres.forTests();
        registry.add("spring.datasource.url", () -> pg.getJdbcUrl("postgres", "postgres"));
        registry.add("spring.datasource.username", () -> "postgres");
        registry.add("spring.datasource.password", () -> "");
    }

    @Autowired
    protected Environment env;

    @Autowired
    protected JdbcClient jdbc;

    @Autowired
    @Qualifier("viewerCodeLimiter")
    protected FailureRateLimiter viewerLimiter;

    @Autowired
    @Qualifier("signInLimiter")
    protected FailureRateLimiter signInLimiter;

    @Autowired
    @Qualifier("registrationLimiter")
    protected FailureRateLimiter registrationLimiter;

    @BeforeMethod
    void resetLimiters() {
        viewerLimiter.reset();
        signInLimiter.reset();
        registrationLimiter.reset();
    }

    protected ApiClient anonymous() {
        return new ApiClient("http://localhost:" + env.getProperty("local.server.port"));
    }

    /** Signs in as the bootstrapped platform admin, setting its real password on first use. */
    protected synchronized ApiClient admin() {
        ApiClient c = anonymous();
        ApiClient.Response r = c.post("/api/v1/auth/login", "{\"username\":\"admin\",\"password\":\"" + ADMIN_PASSWORD + "\"}");
        if (r.status() == 200) {
            return c;
        }
        c.post("/api/v1/auth/login", "{\"username\":\"admin\",\"password\":\"admin-initial-pass\"}").expect(200);
        c.post("/api/v1/auth/change-password",
                "{\"currentPassword\":\"admin-initial-pass\",\"newPassword\":\"" + ADMIN_PASSWORD + "\"}").expect(204);
        return c;
    }

    /** Creates an organizer through the admin API, signs in and sets a password: ready to use. */
    protected Organizer newOrganizer(String prefix) {
        String username = (prefix + "-" + UUID.randomUUID().toString().substring(0, 8)).toLowerCase();
        ApiClient.Response created = admin().post("/api/v1/admin/organizers",
                "{\"username\":\"" + username + "\",\"displayName\":\"" + prefix + "\",\"phone\":\"9876543210\"}").expect(201);
        String temp = created.json().get("temporaryPassword").asString();
        ApiClient c = anonymous();
        c.post("/api/v1/auth/login", "{\"username\":\"" + username + "\",\"password\":\"" + temp + "\"}").expect(200);
        String password = "pw-" + UUID.randomUUID();
        c.post("/api/v1/auth/change-password",
                "{\"currentPassword\":\"" + temp + "\",\"newPassword\":\"" + password + "\"}").expect(204);
        return new Organizer(c, username, password, UUID.fromString(created.json().get("id").asString()));
    }

    protected record Organizer(ApiClient api, String username, String password, UUID id) {
    }

    /** Creates a tournament and returns its ID. */
    protected UUID createTournament(ApiClient api, String name) {
        ApiClient.Response r = api.post("/api/v1/tournaments", "{\"name\":\"" + name + "\"}",
                "Idempotency-Key", UUID.randomUUID().toString()).expect(201);
        return UUID.fromString(r.json().get("id").asString());
    }

    /** The registration token for a tournament, resolved through the organizer access API. */
    protected String registrationToken(ApiClient api, UUID tid) {
        String url = api.get("/api/v1/tournaments/" + tid + "/access").expect(200).json().get("registrationUrl").asString();
        return url.substring(url.lastIndexOf('/') + 1);
    }

    /** A solid-colour PNG of the given size. */
    protected static byte[] png(int w, int h) {
        java.awt.image.BufferedImage img = new java.awt.image.BufferedImage(w, h, java.awt.image.BufferedImage.TYPE_INT_RGB);
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        try {
            javax.imageio.ImageIO.write(img, "png", out);
        } catch (java.io.IOException e) {
            throw new RuntimeException(e);
        }
        return out.toByteArray();
    }

    protected String viewerCode(ApiClient api, UUID tid) {
        return api.get("/api/v1/tournaments/" + tid + "/access").expect(200).json().get("viewerCode").asString();
    }
}
```

<!-- FILE: app/src/test/java/com/bolibazz/support/Postgres.java -->
### `app/src/test/java/com/bolibazz/support/Postgres.java`
```java
package com.bolibazz.support;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;

/** A real PostgreSQL server started from Maven-provided binaries: no Docker needed, works on Windows, macOS and Linux. */
public final class Postgres {

    private static EmbeddedPostgres testInstance;

    private Postgres() {
    }

    /** One throw-away server per test JVM, shared by all integration tests. */
    public static synchronized EmbeddedPostgres forTests() {
        if (testInstance == null) {
            try {
                testInstance = EmbeddedPostgres.builder().start();
            } catch (IOException e) {
                throw new UncheckedIOException("Could not start embedded PostgreSQL", e);
            }
            Runtime.getRuntime().addShutdownHook(new Thread(() -> {
                try {
                    testInstance.close();
                } catch (IOException ignored) {
                    // shutting down anyway
                }
            }));
        }
        return testInstance;
    }

    /** Local development server whose data survives restarts (kept in app/.local-data/postgres). */
    public static EmbeddedPostgres forLocalDev(Path dataDirectory, int port) {
        try {
            return EmbeddedPostgres.builder()
                    .setDataDirectory(dataDirectory)
                    .setCleanDataDirectory(false)
                    .setPort(port)
                    .start();
        } catch (IOException e) {
            throw new UncheckedIOException("Could not start embedded PostgreSQL in " + dataDirectory, e);
        }
    }
}
```

<!-- FILE: app/src/test/java/com/bolibazz/support/SseListener.java -->
### `app/src/test/java/com/bolibazz/support/SseListener.java`
```java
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
```
