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
