package com.example.notes;

import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

@Component
class Teams {
    private final JdbcClient jdbc;

    Teams(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    record Team(long id, String name) {}

    List<Team> forUser(String username) {
        return jdbc.sql("""
                SELECT t.id, t.name FROM teams t JOIN memberships m ON t.id = m.team_id
                WHERE m.username = ? ORDER BY t.id
                """).param(username).query(Team.class).list();
    }

    boolean includes(long teamId, String username) {
        return jdbc.sql("""
                SELECT EXISTS(SELECT 1 FROM memberships WHERE team_id = ? AND username = ?)
                """).param(teamId).param(username).query(Boolean.class).single();
    }
}
