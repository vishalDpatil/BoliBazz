package com.bolibazz.auction;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bolibazz.auction.CaptainDraw.Command;
import com.bolibazz.auction.CaptainDraw.Stage;
import com.bolibazz.shared.ApiException;
import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class CaptainDrawTest {
    private static List<UUID> ids() {
        return IntStream.range(0, 6).mapToObj(i -> UUID.randomUUID()).toList();
    }

    private Command step(String action, String choice) {
        return new Command(action, false, null, null, choice);
    }

    @Test
    void AC_DRAW_01_sixIndependentRoundsPersistWithoutReplacement() {
        var owners = List.of("A", "B", "C", "D", "E", "F");
        var teams = ids();
        var players = ids();
        var json = JsonMapper.builder().build();
        var draw = CaptainDraw.empty(0).start(new Command("START", false, owners, players, null), teams);
        for (int i = 0; i < 5; i++) {
            draw = draw.advance(step("OWNER", null));
            assertThat(draw.current().team()).isNull();
            draw = draw.advance(step("TEAM", null));
            assertThat(draw.current().captain()).isNull();
            draw = draw.advance(step("CAPTAIN", null));
            assertThat(json.readValue(json.writeValueAsString(draw), CaptainDraw.class)).isEqualTo(draw);
            draw = draw.advance(step("REVEAL", null));
        }
        assertThat(draw.stage()).isEqualTo(Stage.REVEAL);
        draw = draw.advance(step("REVEAL", null));
        assertThat(draw.stage()).isEqualTo(Stage.COMPLETE);
        assertThat(draw.saved()).extracting(CaptainDraw.Pick::owner).containsExactlyInAnyOrderElementsOf(owners);
        assertThat(draw.saved()).extracting(CaptainDraw.Pick::team).containsExactlyInAnyOrderElementsOf(teams);
        assertThat(draw.saved()).extracting(CaptainDraw.Pick::captain).containsExactlyInAnyOrderElementsOf(players);
    }

    @Test
    void AC_DRAW_01_manualValidatesNamesAndSlipsAndAllowsClosing() {
        var teams = ids().subList(0, 2);
        var players = ids().subList(0, 2);
        var empty = CaptainDraw.empty(0);
        assertThatThrownBy(() -> empty.start(new Command("START", true, List.of("A", " a "), players, null), teams))
                .isInstanceOf(ApiException.class).hasMessage("Choose one unique owner and one approved captain per available team.");
        var draw = empty.start(new Command("START", true, List.of("A", "B"), players, null), teams);
        assertThatThrownBy(() -> draw.advance(step("OWNER", "C"))).hasMessage("Choose a remaining slip.");
        assertThatThrownBy(() -> draw.advance(step("TEAM", "B"))).hasMessage("Refresh the draw and try the current step.");
        var reveal = draw.advance(step("OWNER", "A")).advance(step("TEAM", teams.getLast().toString()))
                .advance(step("CAPTAIN", players.getFirst().toString()));
        assertThat(reveal.current()).isEqualTo(new CaptainDraw.Pick("A", teams.getLast(), players.getFirst()));
        assertThat(reveal.advance(step("CLOSE", null)).stage()).isEqualTo(Stage.SETUP);

        // Additional validation branches.
        assertThatThrownBy(() -> empty.start(new Command("START", false, List.of("", "B"), players, null), teams))
                .isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> empty.start(new Command("START", false, List.of("A".repeat(81), "B"), players, null), teams))
                .isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> empty.start(new Command("START", false, List.of("A", "B"), List.of(players.getFirst(), players.getFirst()), null), teams))
                .isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> empty.advance(step("CLOSE", null)))
                .isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> draw.start(new Command("START", false, List.of("X", "Y"), players, null), teams))
                .isInstanceOf(ApiException.class);
        var saved = reveal.advance(step("REVEAL", null)).advance(step("REVEAL", null));
        assertThat(saved.stage()).isEqualTo(Stage.COMPLETE);
        assertThatThrownBy(() -> saved.start(new Command("START", false, List.of("A", "C"), players, null), teams))
                .isInstanceOf(ApiException.class);
    }
}
