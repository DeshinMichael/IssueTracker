package ru.nsu.issuetracker.security.local;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "issuetracker.local.enabled", havingValue = "true")
public class LocalUserInitializer implements ApplicationRunner {
    private final JdbcTemplate jdbc;
    private final LocalUserProperties properties;

    public LocalUserInitializer(JdbcTemplate jdbc, LocalUserProperties properties) {
        this.jdbc = jdbc;
        this.properties = properties;
    }

    @Override
    public void run(ApplicationArguments args) {
        jdbc.update("INSERT INTO users (id, display_name) VALUES (?, ?) ON CONFLICT (id) DO NOTHING",
                properties.userId(), "Локальный пользователь");
    }
}
