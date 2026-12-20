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
