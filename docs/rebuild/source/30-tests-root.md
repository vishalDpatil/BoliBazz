# Backend tests: root

Part of the BoliBazz full-source export. Each file below is exact. Recreate with `python docs/rebuild/restore_from_docs.py <folder>` or copy by hand.

| File | Lines |
|---|---|
| `app/src/test/java/com/bolibazz/ApiContractIT.java` | 35 |
| `app/src/test/java/com/bolibazz/LocalDevApplication.java` | 74 |

<!-- FILE: app/src/test/java/com/bolibazz/ApiContractIT.java -->
### `app/src/test/java/com/bolibazz/ApiContractIT.java`
```java
package com.bolibazz;

import static org.assertj.core.api.Assertions.assertThat;

import com.bolibazz.support.IntegrationTest;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/**
 * The screens' TypeScript types are generated from web/openapi.json. This test fails when the server's API
 * no longer matches that file, so screens and server can't drift apart (LLD 4.6).
 * To accept an intended API change: mvnw -pl app test -Dskip.web=true -Dtest=ApiContractIT -Dbolibazz.updateApi=true
 */
class ApiContractIT extends IntegrationTest {

    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final Path CONTRACT = Path.of("..", "web", "openapi.json");

    @Test
    void serverApiMatchesTheContractTheScreensAreBuiltFrom() throws Exception {
        ObjectNode live = (ObjectNode) JSON.readTree(anonymous().get("/v3/api-docs").expect(200).body());
        live.remove("servers"); // contains the random test port
        if (Boolean.getBoolean("bolibazz.updateApi") || !Files.exists(CONTRACT)) {
            Files.writeString(CONTRACT, JSON.writerWithDefaultPrettyPrinter().writeValueAsString(live) + "\n");
        }
        JsonNode committed = JSON.readTree(Files.readString(CONTRACT));
        assertThat(live)
                .as("The API changed. Rerun with -Dbolibazz.updateApi=true, then rebuild the screens (types are regenerated).")
                .isEqualTo(committed);
    }
}
```

<!-- FILE: app/src/test/java/com/bolibazz/LocalDevApplication.java -->
### `app/src/test/java/com/bolibazz/LocalDevApplication.java`
```java
package com.bolibazz;

import com.bolibazz.support.Postgres;
import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.boot.SpringApplication;

/**
 * Local run with a real, persistent PostgreSQL and no Docker:
 * {@code mvnw -pl app spring-boot:test-run} (see README). Not part of the production JAR.
 */
public final class LocalDevApplication {

    private LocalDevApplication() {
    }

    private static boolean portInUse(int port) {
        try (java.net.Socket ignored = new java.net.Socket("localhost", port)) {
            return true;
        } catch (java.io.IOException e) {
            return false;
        }
    }

    /** A hard stop leaves postmaster.pid behind, and PostgreSQL then refuses to start. Nothing is running, so remove it. */
    private static void deleteStaleLock(Path data, int port) {
        try {
            java.nio.file.Files.deleteIfExists(data.resolve("postmaster.pid"));
            java.nio.file.Files.deleteIfExists(Path.of("/tmp", ".s.PGSQL." + port + ".lock")); // macOS/Linux socket lock
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    public static void main(String[] args) {
        int port = Integer.parseInt(System.getenv().getOrDefault("BOLIBAZZ_LOCAL_DB_PORT", "54329"));
        Path data = Path.of(".local-data", "postgres").toAbsolutePath();
        String url = "jdbc:postgresql://localhost:" + port + "/postgres";
        if (portInUse(port)) {
            // Left running by a run that was stopped hard (closed window, IDE stop): it's our database, reuse it.
            System.out.println("Reusing the local PostgreSQL already running on port " + port);
        } else {
            deleteStaleLock(data, port);
            EmbeddedPostgres pg = Postgres.forLocalDev(data, port);
            url = pg.getJdbcUrl("postgres", "postgres");
            Runtime.getRuntime().addShutdownHook(new Thread(() -> {
                try {
                    pg.close();
                } catch (Exception ignored) {
                    // shutting down anyway
                }
            }));
        }

        // System properties outrank application.properties, so these point the app at the embedded server.
        Map<String, String> props = new LinkedHashMap<>();
        props.put("spring.datasource.url", url);
        props.put("spring.datasource.username", "postgres");
        props.put("spring.datasource.password", "");
        props.put("server.servlet.session.cookie.secure", "false"); // plain http on localhost
        props.put("BOLIBAZZ_ADMIN_USERNAME", System.getenv().getOrDefault("BOLIBAZZ_ADMIN_USERNAME", "admin"));
        props.put("BOLIBAZZ_ADMIN_INITIAL_PASSWORD",
                System.getenv().getOrDefault("BOLIBAZZ_ADMIN_INITIAL_PASSWORD", "change-me-first"));

        props.forEach((k, v) -> {
            if (System.getProperty(k) == null) {
                System.setProperty(k, v);
            }
        });
        SpringApplication.run(BoliBazzApplication.class, args);
    }
}
```
