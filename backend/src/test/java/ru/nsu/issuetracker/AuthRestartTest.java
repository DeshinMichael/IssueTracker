package ru.nsu.issuetracker;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.web.server.servlet.context.ServletWebServerApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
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
        String task;
        String target;
        String returnId;
        List<Map<String, Object>> history;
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
            var created = send(client, port, "/api/projects", cookie, token, "{\"name\":\"Restart\"}");
            assertThat(created.statusCode()).isEqualTo(201);
            project = json.readTree(created.body()).get("id").asString();
            var board = json.readTree(send(client, port, "/api/projects/" + project + "/board", cookie, null, null).body());
            var start = board.get("workflow").get("columns").get(0).get("id").asString();
            target = board.get("workflow").get("columns").get(1).get("id").asString();
            var newTask = send(client, port, "/api/projects/" + project + "/tasks", cookie, token,
                    "{\"title\":\"Restart task\",\"tags\":[\"backend\"]}");
            assertThat(newTask.statusCode()).isEqualTo(201);
            task = json.readTree(newTask.body()).get("id").asString();
            var moved = send(client, port, "/api/projects/" + project + "/tasks/" + task + "/move", cookie, token,
                    "{\"expectedColumnId\":\"" + start + "\",\"targetColumnId\":\"" + target + "\"}");
            assertThat(moved.statusCode()).isEqualTo(200);
            var back = send(client, port, "/api/projects/" + project + "/workflow/transitions", cookie, token,
                    json.writeValueAsString(Map.of("sourceId", target, "targetId", start, "kind", "BACKWARD")));
            assertThat(back.statusCode()).isEqualTo(201);
            returnId = json.readTree(back.body()).get("id").asString();
            history = app.getBean(JdbcTemplate.class).queryForList(
                    "SELECT * FROM activity_events WHERE project_id = ? ORDER BY occurred_at, id", UUID.fromString(project));
            assertThat(history).hasSize(4);
            assertThat(history.stream().map(event -> event.get("event_type")).toList())
                    .containsExactly("PROJECT_CREATED", "TASK_CREATED", "TASK_MOVED", "WORKFLOW_UPDATED");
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
            assertThat(json.readTree(board.body()).get("tasks").get(0).get("columnId").asString()).isEqualTo(target);
            var workflow = json.readTree(board.body()).get("workflow");
            assertThat(workflow.get("transitions").values()).anySatisfy(edge -> {
                assertThat(edge.get("id").asString()).isEqualTo(returnId);
                assertThat(edge.get("kind").asString()).isEqualTo("BACKWARD");
            });
            var details = send(client, port, "/api/projects/" + project + "/tasks/" + task, cookie, null, null);
            assertThat(details.statusCode()).isEqualTo(200);
            var saved = json.readTree(details.body());
            assertThat(saved.get("columnId").asString()).isEqualTo(target);
            assertThat(saved.get("tags").get(0).asString()).isEqualTo("backend");
            assertThat(saved.get("creator").get("id")).isEqualTo(json.readTree(login.body()).get("id"));
            var persisted = app.getBean(JdbcTemplate.class).queryForList(
                    "SELECT * FROM activity_events WHERE project_id = ? ORDER BY occurred_at, id", UUID.fromString(project));
            assertThat(persisted).isEqualTo(history);
            assertThat(persisted).allSatisfy(event -> {
                assertThat(event.get("actor_id").toString()).isEqualTo(json.readTree(login.body()).get("id").asString());
                assertThat(event.get("actor_name")).isEqualTo("Restart");
            });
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
