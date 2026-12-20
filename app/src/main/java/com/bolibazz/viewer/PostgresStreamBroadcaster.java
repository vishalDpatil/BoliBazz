package com.bolibazz.viewer;

import com.bolibazz.viewer.ViewerStreamHub.StreamEvent;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import javax.sql.DataSource;
import org.postgresql.PGConnection;
import org.postgresql.PGNotification;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/**
 * Multi-instance SSE relay backed by PostgreSQL {@code LISTEN / NOTIFY}.
 * Publishes committed tournament events to all app instances and feeds local {@link ViewerStreamHub} emitters.
 */
@Component
public class PostgresStreamBroadcaster {

    static final String CHANNEL = "bolibazz_stream";
    private static final int MAX_NOTIFY_BYTES = 7500;
    private static final Logger log = LoggerFactory.getLogger(PostgresStreamBroadcaster.class);

    public record Envelope(UUID tid, StreamEvent event) {
    }

    private final DataSource dataSource;
    private final JdbcClient jdbc;
    private final ViewerStreamHub hub;
    private final JsonMapper json;
    private final AtomicBoolean running = new AtomicBoolean(true);
    private Thread listenerThread;

    public PostgresStreamBroadcaster(DataSource dataSource, JdbcClient jdbc, ViewerStreamHub hub, JsonMapper json) {
        this.dataSource = dataSource;
        this.jdbc = jdbc;
        this.hub = hub;
        this.json = json;
    }

    @PostConstruct
    void start() {
        listenerThread = new Thread(this::listenLoop, "pg-stream-listener");
        listenerThread.setDaemon(true);
        listenerThread.start();
    }

    @PreDestroy
    void stop() {
        running.set(false);
        if (listenerThread != null) {
            listenerThread.interrupt();
        }
    }

    /** Delivers immediately to local emitters and notifies peer instances via PostgreSQL. */
    public void broadcast(UUID tid, StreamEvent event) {
        hub.publish(tid, event);
        try {
            String payload = json.writeValueAsString(new Envelope(tid, event));
            if (payload.length() <= MAX_NOTIFY_BYTES) {
                jdbc.sql("SELECT pg_notify(:channel, :payload)")
                        .param("channel", CHANNEL)
                        .param("payload", payload)
                        .query(String.class)
                        .optional();
            }
        } catch (Exception e) {
            log.debug("pg_notify failed for tournament {}: {}", tid, e.getMessage());
        }
    }

    private void listenLoop() {
        while (running.get()) {
            try (Connection conn = dataSource.getConnection();
                 Statement stmt = conn.createStatement()) {
                stmt.execute("LISTEN " + CHANNEL);
                PGConnection pgConn = conn.unwrap(PGConnection.class);
                while (running.get() && !conn.isClosed()) {
                    PGNotification[] notifications = pgConn.getNotifications(500);
                    if (notifications != null) {
                        for (PGNotification n : notifications) {
                            handleNotification(n.getParameter());
                        }
                    }
                }
            } catch (SQLException e) {
                if (running.get()) {
                    log.debug("Stream listener reconnecting after SQL error: {}", e.getMessage());
                    sleepQuietly(1000);
                }
            } catch (Exception e) {
                if (running.get()) {
                    log.debug("Stream listener error: {}", e.getMessage());
                    sleepQuietly(1000);
                }
            }
        }
    }

    void handleNotification(String payload) {
        if (payload == null || payload.isBlank()) {
            return;
        }
        try {
            Envelope env = json.readValue(payload, Envelope.class);
            if (env != null && env.tid() != null && env.event() != null) {
                hub.publish(env.tid(), env.event());
            }
        } catch (Exception e) {
            log.debug("Ignoring malformed stream notification: {}", e.getMessage());
        }
    }

    private static void sleepQuietly(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
        }
    }
}
