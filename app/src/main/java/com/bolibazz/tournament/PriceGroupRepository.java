package com.bolibazz.tournament;

import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class PriceGroupRepository {

    public record PriceGroup(UUID id, String name, int price, int version) {
    }

    private final JdbcClient jdbc;

    public PriceGroupRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public List<PriceGroup> list(UUID tournamentId) {
        return jdbc.sql("SELECT id, name, price, version FROM price_group WHERE tournament_id = :tid ORDER BY price DESC, lower(name)")
                .param("tid", tournamentId)
                .query((rs, n) -> new PriceGroup((UUID) rs.getObject("id"), rs.getString("name"), rs.getInt("price"),
                        rs.getInt("version")))
                .list();
    }

    public void insert(UUID id, UUID tournamentId, String name, int price) {
        jdbc.sql("INSERT INTO price_group (id, tournament_id, name, price) VALUES (:id, :tid, :n, :p)")
                .param("id", id).param("tid", tournamentId).param("n", name).param("p", price).update();
    }

    public boolean update(UUID tournamentId, UUID id, String name, int price, int expectedVersion) {
        return jdbc.sql("""
                UPDATE price_group SET name = :n, price = :p, version = version + 1
                WHERE tournament_id = :tid AND id = :id AND version = :v""")
                .param("n", name).param("p", price).param("tid", tournamentId).param("id", id).param("v", expectedVersion)
                .update() == 1;
    }

    public boolean delete(UUID tournamentId, UUID id) {
        return jdbc.sql("DELETE FROM price_group WHERE tournament_id = :tid AND id = :id")
                .param("tid", tournamentId).param("id", id).update() == 1;
    }
}
