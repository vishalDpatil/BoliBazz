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
        "server.shutdown=immediate",
        "server.servlet.session.cookie.secure=false",
        "BOLIBAZZ_ADMIN_USERNAME=admin",
        "BOLIBAZZ_ADMIN_INITIAL_PASSWORD=admin-initial-pass",
        "BOLIBAZZ_SWAGGER_ENABLED=true",
        "bolibazz.export-dir=target/test-exports",
        // Module 2's tests create many organizers/registrations from the same loopback address in one
        // run; the production per-address limits (20/min, 5/min) are too tight for that, so raise them
        // here rather than resetting the limiter before every single HTTP call.
        "bolibazz.auth.max-sign-ins-per-minute=100000",
        "bolibazz.registration.max-submissions-per-minute=100000",
        "bolibazz.auth.max-reset-requests-per-minute=100000"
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

    @Autowired
    @Qualifier("passwordResetLimiter")
    protected FailureRateLimiter passwordResetLimiter;

    @BeforeMethod
    void resetLimiters() {
        viewerLimiter.reset();
        signInLimiter.reset();
        registrationLimiter.reset();
        passwordResetLimiter.reset();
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

    /** Creates an organizer through the admin API, completes the one-time setup link and signs in. */
    protected Organizer newOrganizer(String prefix) {
        String username = (prefix + "-" + UUID.randomUUID().toString().substring(0, 8)).toLowerCase();
        ApiClient.Response created = admin().post("/api/v1/admin/organizers",
                "{\"username\":\"" + username + "\",\"displayName\":\"" + prefix + "\",\"phone\":\"9876543210\"}").expect(201);
        String path = created.json().get("path").asString();
        String token = path.substring(path.indexOf("token=") + "token=".length());
        String password = "pw-" + UUID.randomUUID();
        anonymous().post("/api/v1/auth/password-action/complete",
                "{\"token\":\"" + token + "\",\"newPassword\":\"" + password + "\"}").expect(204);
        ApiClient c = anonymous();
        c.post("/api/v1/auth/login", "{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}").expect(200);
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
