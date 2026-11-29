package dev.stablecoin.agent.answering.archfixture.applicationjdbc.application;

import org.springframework.jdbc.core.JdbcTemplate;

/** Violates the application-persistence rule: an application-layer listener that writes through JDBC itself. */
public class ListenerUsingJdbc {

    private final JdbcTemplate jdbcTemplate;

    public ListenerUsingJdbc(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public void onEvent(String id) {
        jdbcTemplate.update("INSERT INTO event_inbox (event_id) VALUES (?)", id);
    }
}
