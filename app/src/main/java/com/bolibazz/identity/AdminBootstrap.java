package com.bolibazz.identity;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/** Creates the platform admin on first start from BOLIBAZZ_ADMIN_USERNAME / BOLIBAZZ_ADMIN_INITIAL_PASSWORD. */
@Component
public class AdminBootstrap implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AdminBootstrap.class);

    private final AuthService auth;
    private final String username;
    private final String initialPassword;

    public AdminBootstrap(AuthService auth,
                          @Value("${BOLIBAZZ_ADMIN_USERNAME:}") String username,
                          @Value("${BOLIBAZZ_ADMIN_INITIAL_PASSWORD:}") String initialPassword) {
        this.auth = auth;
        this.username = username;
        this.initialPassword = initialPassword;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (username.isBlank() || initialPassword.isBlank()) {
            log.info("No BOLIBAZZ_ADMIN_USERNAME / BOLIBAZZ_ADMIN_INITIAL_PASSWORD set; skipping platform admin bootstrap.");
            return;
        }
        if (auth.bootstrapAdmin(username, initialPassword)) {
            log.info("Created platform admin '{}'. Sign in and set a new password.", username);
        }
    }
}
