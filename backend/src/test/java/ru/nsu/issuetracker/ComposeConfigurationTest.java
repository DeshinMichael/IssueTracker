package ru.nsu.issuetracker;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.jdbc.autoconfigure.JdbcConnectionDetails;
import org.springframework.jdbc.core.JdbcTemplate;
import ru.nsu.issuetracker.security.local.LocalUserProperties;

import static org.assertj.core.api.Assertions.assertThat;

class ComposeConfigurationTest {
    @TempDir Path directory;

    static Stream<Arguments> environmentFiles() {
        return Stream.of(
                Arguments.of("""
                        POSTGRES_DB='issuetracker'
                        POSTGRES_USER='issuetracker'
                        POSTGRES_PASSWORD='pass $ # \\ ${literal}'
                        """, "pass $ # \\ ${literal}"),
                Arguments.of("""
                        POSTGRES_DB="issuetracker" # database
                        POSTGRES_USER="issuetracker"
                        POSTGRES_PASSWORD="pass $$ # \\\\ path"
                        """, "pass $ # \\ path"),
                Arguments.of("""
                        REVIEW_DATABASE=issuetracker
                        POSTGRES_DB=${REVIEW_DATABASE}
                        POSTGRES_USER=issuetracker
                        POSTGRES_PASSWORD=plain-pass#tag\\path
                        """, "plain-pass#tag\\path"));
    }

    @ParameterizedTest
    @MethodSource("environmentFiles")
    void connectsUsingComposeResolvedCredentials(String environment, String password) throws Exception {
        var compose = directory.resolve("compose.yaml");
        Files.writeString(directory.resolve(".env"), environment);
        Files.writeString(compose, """
                name: issuetracker-review-%s
                services:
                  postgres:
                    image: postgres:18@sha256:c699303802144847d238196173655dbbecf7a96aeca1565f2b02eb671a1f0b6b
                    environment:
                      POSTGRES_DB: ${POSTGRES_DB:?}
                      POSTGRES_USER: ${POSTGRES_USER:?}
                      POSTGRES_PASSWORD: ${POSTGRES_PASSWORD:?}
                    ports:
                      - "127.0.0.1::5432"
                    healthcheck:
                      test: ["CMD-SHELL", "pg_isready -U $$POSTGRES_USER -d $$POSTGRES_DB"]
                      interval: 1s
                      timeout: 3s
                      retries: 30
                """.formatted(UUID.randomUUID().toString().substring(0, 8)));

        try (var context = new SpringApplicationBuilder(IssueTrackerApplication.class).run(
                "--spring.docker.compose.file=" + compose,
                "--spring.docker.compose.skip.in-tests=false",
                "--spring.docker.compose.readiness.timeout=" + Duration.ofSeconds(60),
                "--spring.profiles.active=local",
                "--server.port=0")) {
            var connection = context.getBean(JdbcConnectionDetails.class);
            assertThat(connection.getUsername()).isEqualTo("issuetracker");
            assertThat(connection.getPassword()).isEqualTo(password);
            var jdbc = context.getBean(JdbcTemplate.class);
            assertThat(jdbc.queryForObject("SELECT current_database()", String.class)).isEqualTo("issuetracker");
            var local = context.getBean(LocalUserProperties.class);
            assertThat(local.enabled()).isTrue();
            assertThat(jdbc.queryForObject("SELECT count(*) FROM users WHERE id = ?", Long.class, local.userId()))
                    .isEqualTo(1L);
        } finally {
            var cleanup = new ProcessBuilder("docker", "compose", "-f", compose.toString(), "down", "--volumes")
                    .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                    .redirectError(ProcessBuilder.Redirect.DISCARD)
                    .start();
            assertThat(cleanup.waitFor(30, TimeUnit.SECONDS)).isTrue();
            assertThat(cleanup.exitValue()).isZero();
        }
    }
}
