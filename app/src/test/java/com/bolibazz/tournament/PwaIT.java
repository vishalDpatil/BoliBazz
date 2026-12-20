package com.bolibazz.tournament;

import static org.assertj.core.api.Assertions.assertThat;

import com.bolibazz.support.IntegrationTest;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import org.junit.jupiter.api.Test;

/** The installable-app files are served as files, not swallowed by the screens' client-side routes. */
class PwaIT extends IntegrationTest {

    @Test
    void manifestServiceWorkerAndIconsAreServedWithTheirOwnTypes() throws Exception {
        org.junit.jupiter.api.Assumptions.assumeTrue(getClass().getResource("/static/index.html") != null,
                "screens not built (-Dskip.web=true)");
        assertThat(contentType("/manifest.json")).startsWith("application/json");
        assertThat(contentType("/sw.js")).contains("javascript");
        assertThat(contentType("/icons/icon-192.png")).isEqualTo("image/png");
        assertThat(contentType("/icons/maskable-512.png")).isEqualTo("image/png");
        assertThat(contentType("/t/some-id/setup")).startsWith("text/html"); // client-side route -> app shell
    }

    private String contentType(String path) throws Exception {
        HttpResponse<Void> r = HttpClient.newHttpClient().send(HttpRequest.newBuilder(
                URI.create("http://localhost:" + env.getProperty("local.server.port") + path)).build(),
                HttpResponse.BodyHandlers.discarding());
        assertThat(r.statusCode()).as(path).isEqualTo(200);
        return r.headers().firstValue("Content-Type").orElse("");
    }
}
