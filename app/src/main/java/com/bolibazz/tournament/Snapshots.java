package com.bolibazz.tournament;

import com.bolibazz.tournament.rules.Rules;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Reusable settings (C-59, BR-SET-10): rules, price groups and optionally team names, codes and logos.
 * Never players, payments, scores or access credentials (AC-SET-03).
 */
@Component
public class Snapshots {

    public static final int TEMPLATE_SCHEMA_VERSION = 1;

    public record Logo(String mime, int width, int height, String sha256, byte[] content) {
    }

    public record TeamSpec(int position, String name, String shortCode, Logo logo) {
    }

    public record GroupSpec(String name, int price) {
    }

    /** {@code teams} is null when teams are not part of the snapshot. */
    public record Snapshot(Rules rules, List<GroupSpec> priceGroups, List<TeamSpec> teams) {

        public Map<String, Integer> groupPrices() {
            Map<String, Integer> m = new LinkedHashMap<>();
            priceGroups.forEach(g -> m.put(g.name(), g.price()));
            return m;
        }
    }

    private final RulesRepository rules;
    private final PriceGroupRepository groups;
    private final TeamRepository teams;
    private final ImageRepository images;
    private final JsonMapper json;

    public Snapshots(RulesRepository rules, PriceGroupRepository groups, TeamRepository teams, ImageRepository images,
                     JsonMapper json) {
        this.rules = rules;
        this.groups = groups;
        this.teams = teams;
        this.images = images;
        this.json = json;
    }

    public static Snapshot defaults() {
        return new Snapshot(Rules.defaults(), List.of(), null);
    }

    /** The caller must already have checked that the organizer owns this tournament. */
    public Snapshot ofTournament(UUID tid, boolean includeTeams) {
        Rules r = rules.find(tid).orElseThrow().rules();
        List<GroupSpec> g = groups.list(tid).stream().map(x -> new GroupSpec(x.name(), x.price())).toList();
        List<TeamSpec> t = null;
        if (includeTeams) {
            t = new ArrayList<>();
            for (TeamRepository.TeamRow row : teams.list(tid)) {
                Logo logo = row.logoImageId() == null ? null : images.find(tid, row.logoImageId())
                        .map(i -> new Logo(i.mime(), i.width(), i.height(), i.sha256(), i.content())).orElse(null);
                t.add(new TeamSpec(row.position(), row.name(), row.shortCode(), logo));
            }
        }
        return new Snapshot(r, g, t);
    }

    // ---- template JSON (stored in settings_template) ----

    public String rulesJson(Rules r) {
        return json.writeValueAsString(Map.of("schemaVersion", TEMPLATE_SCHEMA_VERSION, "rules", r));
    }

    public String groupsJson(List<GroupSpec> g) {
        return json.writeValueAsString(g);
    }

    public String teamsJson(List<TeamSpec> t) {
        if (t == null) {
            return null;
        }
        List<Map<String, Object>> out = new ArrayList<>();
        for (TeamSpec s : t) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("position", s.position());
            m.put("name", s.name());
            m.put("shortCode", s.shortCode());
            if (s.logo() != null) {
                m.put("logo", Map.of("mime", s.logo().mime(), "width", s.logo().width(), "height", s.logo().height(),
                        "sha256", s.logo().sha256(), "base64", Base64.getEncoder().encodeToString(s.logo().content())));
            }
            out.add(m);
        }
        return json.writeValueAsString(out);
    }

    /**
     * Reads a stored template. Fields added to the rules after the template was saved come back empty
     * and are reported by the validator, so an old template can never create an invalid tournament.
     */
    public Snapshot fromTemplate(String rulesJson, String groupsJson, String teamsJson, boolean includeTeams) {
        Rules r = json.treeToValue(json.readTree(rulesJson).get("rules"), Rules.class);
        List<GroupSpec> g = new ArrayList<>();
        for (JsonNode n : json.readTree(groupsJson)) {
            g.add(new GroupSpec(n.get("name").asString(), n.get("price").asInt()));
        }
        List<TeamSpec> t = null;
        if (includeTeams && teamsJson != null) {
            t = new ArrayList<>();
            for (JsonNode n : json.readTree(teamsJson)) {
                JsonNode l = n.get("logo");
                Logo logo = l == null || l.isNull() ? null : new Logo(l.get("mime").asString(), l.get("width").asInt(),
                        l.get("height").asInt(), l.get("sha256").asString(), Base64.getDecoder().decode(l.get("base64").asString()));
                t.add(new TeamSpec(n.get("position").asInt(), n.get("name").asString(), n.get("shortCode").asString(), logo));
            }
        }
        return new Snapshot(r, g, t);
    }
}
