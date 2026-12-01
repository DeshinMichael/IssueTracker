package ru.nsu.issuetracker;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.web.server.servlet.context.ServletWebServerApplicationContext;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;

class AuthRestartTest extends PostgresTestSupport {
    @Test
    void restartPreservesCredentialsAndProjectsButRequiresNewLogin() throws Exception {
        var client = HttpClient.newHttpClient();
        var json = JsonMapper.builder().build();
        var email = UUID.randomUUID() + "@example.com";
        String cookie;
        String project;
        try (var app = start()) {
            int port = app.getWebServer().getPort();
            var csrf = send(client, port, "/api/auth/csrf", null, null, null);
            cookie = cookie(csrf);
            var token = json.readTree(csrf.body()).get("token").asString();
            var registered = send(client, port, "/api/auth/register", cookie, token,
                    "{\"email\":\"" + email + "\",\"name\":\"Restart\",\"password\":\"Password123\"}");
            assertThat(registered.statusCode()).isEqualTo(201);
            cookie = cookie(registered);
            token = json.readTree(send(client, port, "/api/auth/csrf", cookie, null, null).body()).get("token").asString();
            var created = send(client, port, "/api/projects", cookie, token, "{\"name\":\"Restart\",\"boardType\":\"BASIC\"}");
            assertThat(created.statusCode()).isEqualTo(201);
            project = json.readTree(created.body()).get("id").asString();
        }
        try (var app = start()) {
            int port = app.getWebServer().getPort();
            assertThat(send(client, port, "/api/auth/me", cookie, null, null).statusCode()).isEqualTo(401);
            var csrf = send(client, port, "/api/auth/csrf", null, null, null);
            cookie = cookie(csrf);
            var token = json.readTree(csrf.body()).get("token").asString();
            var login = send(client, port, "/api/auth/login", cookie, token,
                    "{\"email\":\"" + email + "\",\"password\":\"Password123\"}");
            assertThat(login.statusCode()).isEqualTo(200);
            cookie = cookie(login);
            var board = send(client, port, "/api/projects/" + project + "/board", cookie, null, null);
            assertThat(board.statusCode()).isEqualTo(200);
            assertThat(json.readTree(board.body()).get("project").get("id").asString()).isEqualTo(project);
        }
    }

    private ServletWebServerApplicationContext start() {
        return (ServletWebServerApplicationContext) new SpringApplicationBuilder(IssueTrackerApplication.class).run(
                "--server.port=0", "--spring.config.import=", "--spring.docker.compose.enabled=false",
                "--issuetracker.local.enabled=false", "--spring.datasource.url=" + POSTGRES.getJdbcUrl(),
                "--spring.datasource.username=" + POSTGRES.getUsername(), "--spring.datasource.password=" + POSTGRES.getPassword());
    }

    private String cookie(HttpResponse<String> response) {
        return response.headers().firstValue("set-cookie").orElseThrow().split(";", 2)[0];
    }

    private HttpResponse<String> send(HttpClient client, int port, String path, String cookie, String token, String body)
            throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path)).timeout(Duration.ofSeconds(15));
        if (cookie != null) {
            request.header("Cookie", cookie);
        }
        if (token != null) {
            request.header("X-CSRF-Token", token);
        }
        if (body != null) {
            request.header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofString(body));
        }
        return client.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }
}
