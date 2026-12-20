package ru.nsu.issuetracker;

import java.net.CookieManager;
import java.net.CookiePolicy;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.tomcat.TomcatWebServer;
import org.springframework.boot.web.server.servlet.context.ServletWebServerApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"spring.config.import=", "issuetracker.local.enabled=false"})
class AuthApiTest extends PostgresTestSupport {
    @Value("${local.server.port}") int port;
    @Autowired JdbcTemplate jdbc;
    @Autowired JsonMapper json;
    @Autowired PasswordEncoder passwords;
    @Autowired ServletWebServerApplicationContext context;

    @Test
    void registrationNormalizesCredentialsHashesFullPasswordAndStartsSession() throws Exception {
        var browser = new Browser();
        var email = email();
        var password = " " + "я".repeat(125) + "x ";
        browser.csrf();
        var oldSession = browser.sessionId();
        var result = browser.post("/api/auth/register", Map.of("email", "  " + email.toUpperCase() + "  ",
                "name", "  Иван  ", "password", password));
        assertThat(result.statusCode()).isEqualTo(201);
        var user = body(result);
        assertThat(user.get("email").asString()).isEqualTo(email);
        assertThat(user.get("name").asString()).isEqualTo("Иван");
        assertThat(user.has("password")).isFalse();
        assertThat(user.has("passwordHash")).isFalse();
        assertThat(browser.sessionId()).isNotEqualTo(oldSession);
        assertThat(result.headers().allValues("set-cookie").toString())
                .contains("SESSION_ID=", "HttpOnly", "SameSite=Lax", "Path=/");
        var hash = jdbc.queryForObject("SELECT password_hash FROM users WHERE email = ?", String.class, email);
        assertThat(hash).isNotEqualTo(password);
        assertThat(passwords.matches(password, hash)).isTrue();
        assertThat(passwords.matches(password.substring(0, 100) + "different", hash)).isFalse();
        assertThat(body(browser.get("/api/auth/me")).get("id").asString()).isEqualTo(user.get("id").asString());
    }

    @Test
    void loginRotatesSessionAndLogoutRevokesSessionAndToken() throws Exception {
        var browser = new Browser();
        var email = email();
        browser.register(email);
        var firstSession = browser.sessionId();
        var staleToken = browser.token;
        assertError(browser.post("/api/auth/logout", Map.of()), 403, "CSRF_INVALID");
        browser.csrf();
        assertThat(browser.token).isNotEqualTo(staleToken);
        var logout = browser.post("/api/auth/logout", Map.of());
        assertThat(logout.statusCode()).isEqualTo(204);
        assertThat(logout.body()).isEmpty();
        assertThat(logout.headers().allValues("set-cookie").toString()).contains("SESSION_ID=", "Max-Age=0");
        assertError(browser.get("/api/auth/me"), 401, "UNAUTHORIZED");
        assertError(browser.post("/api/auth/login", Map.of("email", email, "password", "Password123")),
                403, "CSRF_INVALID");
        browser.csrf();
        var anonymousSession = browser.sessionId();
        var beforeLoginToken = browser.token;
        assertThat(browser.post("/api/auth/login", Map.of("email", email.toUpperCase(), "password", "Password123"))
                .statusCode()).isEqualTo(200);
        assertThat(browser.sessionId()).isNotEqualTo(anonymousSession).isNotEqualTo(firstSession);
        assertError(browser.post("/api/auth/logout", Map.of()), 403, "CSRF_INVALID");
        browser.csrf();
        assertThat(browser.token).isNotEqualTo(beforeLoginToken);
        var oldCookie = HttpClient.newHttpClient().send(HttpRequest.newBuilder(url("/api/auth/me"))
                .header("Cookie", "SESSION_ID=" + anonymousSession).GET().build(), HttpResponse.BodyHandlers.ofString());
        assertError(oldCookie, 401, "UNAUTHORIZED");
    }

    @Test
    void missingAndExpiredSessionsReturnJsonUnauthorizedBeforeCsrf() throws Exception {
        var browser = new Browser();
        assertError(browser.get("/api/projects"), 401, "UNAUTHORIZED");
        assertError(browser.post("/api/projects", Map.of("name", "Private")), 401, "UNAUTHORIZED");
        assertError(browser.post("/api/auth/register", Map.of()), 403, "CSRF_INVALID");
        browser.register(email());
        var server = (TomcatWebServer) context.getWebServer();
        for (var child : server.getTomcat().getHost().findChildren()) {
            var manager = ((org.apache.catalina.Context) child).getManager();
            var session = manager.findSession(browser.sessionId());
            if (session != null) {
                session.expire();
            }
        }
        assertError(browser.get("/api/auth/me"), 401, "UNAUTHORIZED");
        assertError(browser.post("/api/projects", Map.of("name", "Expired")), 401, "UNAUTHORIZED");
    }

    @Test
    void rejectsInvalidCredentialsAndValidationWithoutCreatingUsers() throws Exception {
        var browser = new Browser();
        browser.csrf();
        var email = email();
        for (var input : List.of(
                Map.of("email", "invalid", "name", "Name", "password", "Password123"),
                Map.of("email", email, "name", " ", "password", "Password123"),
                Map.of("email", email, "name", "Name", "password", "short"),
                Map.of("email", email, "name", "Name", "password", "x".repeat(129)))) {
            var response = browser.post("/api/auth/register", input);
            assertError(response, 400, "VALIDATION_ERROR");
            assertThat(body(response).get("fieldErrors").isEmpty()).isFalse();
        }
        assertThat(jdbc.queryForObject("SELECT count(*) FROM users WHERE email = ?", Long.class, email)).isZero();
        assertError(browser.post("/api/auth/register", Map.of("email", email, "name", "Name", "password", "Password123",
                "ownerId", UUID.randomUUID().toString())), 400, "INVALID_REQUEST");
        browser.register(email);
        browser.csrf();
        assertError(browser.post("/api/auth/login", Map.of("email", email, "password", "WrongPassword")),
                401, "INVALID_CREDENTIALS");
        assertError(browser.post("/api/auth/login", Map.of("email", email(), "password", "WrongPassword")),
                401, "INVALID_CREDENTIALS");
    }

    @Test
    void concurrentRegistrationsWithSameEmailReturnCreatedAndConflict() throws Exception {
        var email = email();
        var first = new Browser();
        var second = new Browser();
        first.csrf();
        second.csrf();
        var start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var one = executor.submit(() -> {
                start.await();
                return first.post("/api/auth/register", registration(email));
            });
            var two = executor.submit(() -> {
                start.await();
                return second.post("/api/auth/register", registration(email.toUpperCase()));
            });
            start.countDown();
            var a = one.get();
            var b = two.get();
            assertThat(List.of(a.statusCode(), b.statusCode())).containsExactlyInAnyOrder(201, 409);
            assertError(a.statusCode() == 409 ? a : b, 409, "EMAIL_ALREADY_EXISTS");
        }
        assertThat(jdbc.queryForObject("SELECT count(*) FROM users WHERE email = ?", Long.class, email)).isEqualTo(1);
    }

    @ParameterizedTest
    @ValueSource(strings = {"user@a..example.com", "user@-example.com", "user@example-.com", "user@example.com.",
            "user@.example.com", ".user@example.com", "user.@example.com", "first..last@example.com",
            "user name@example.com", "user@example .com", "user@@example.com", "@example.com"})
    void rejectsMalformedEmailInRegistrationAndLogin(String email) throws Exception {
        var browser = new Browser();
        browser.csrf();
        for (var endpoint : List.of("/api/auth/register", "/api/auth/login")) {
            var input = endpoint.endsWith("register") ? registration(email)
                    : Map.of("email", email, "password", "Password123");
            var response = browser.post(endpoint, input);
            assertError(response, 400, "VALIDATION_ERROR");
            var error = body(response).get("fieldErrors").get(0);
            assertThat(error.get("field").asString()).isEqualTo("email");
            assertThat(error.get("code").asString()).isEqualTo("INVALID_FORMAT");
        }
        assertThat(jdbc.queryForObject("SELECT count(*) FROM users WHERE email = ?", Long.class, email)).isZero();
        assertError(browser.get("/api/auth/me"), 401, "UNAUTHORIZED");
    }

    @ParameterizedTest
    @ValueSource(strings = {"first.last+tag@sub.example.com", "user@xn--e1afmkfd.xn--p1ai", "user@пример.рф"})
    void acceptsValidEmailFormsAndAllowsLogin(String email) throws Exception {
        var browser = new Browser();
        browser.register(email);
        browser.csrf();
        assertThat(browser.post("/api/auth/logout", Map.of()).statusCode()).isEqualTo(204);
        browser.csrf();
        var login = browser.post("/api/auth/login", Map.of("email", email, "password", "Password123"));
        assertThat(login.statusCode()).as(login.body()).isEqualTo(200);
        assertThat(body(login).get("email").asString()).isEqualTo(email);
    }

    @Test
    void twoUsersKeepIndependentSessionsAndCannotReadEachOthersProjects() throws Exception {
        var first = new Browser();
        var second = new Browser();
        first.register(email());
        second.register(email());
        first.csrf();
        second.csrf();
        var firstUser = body(first.get("/api/auth/me")).get("id").asString();
        var secondUser = body(second.get("/api/auth/me")).get("id").asString();
        assertThat(firstUser).isNotEqualTo(secondUser);
        var created = first.post("/api/projects", Map.of("name", "Private"));
        assertThat(created.statusCode()).isEqualTo(201);
        assertThat(body(created).has("boardType")).isFalse();
        var project = body(created).get("id").asString();
        assertThat(jdbc.queryForObject("SELECT user_id FROM project_members WHERE project_id = ?", UUID.class,
                UUID.fromString(project))).isEqualTo(UUID.fromString(firstUser));
        assertThat(body(second.get("/api/projects")).get("items").isEmpty()).isTrue();
        assertError(second.get("/api/projects/" + project + "/board"), 404, "PROJECT_NOT_FOUND");
        assertThat(first.post("/api/auth/logout", Map.of()).statusCode()).isEqualTo(204);
        assertThat(body(second.get("/api/auth/me")).get("id").asString()).isEqualTo(secondUser);
    }

    @Test
    void projectMembershipGrantsBoardAccess() throws Exception {
        var creator = new Browser();
        var member = new Browser();
        creator.register(email());
        member.register(email());
        creator.csrf();
        var created = creator.post("/api/projects", Map.of("name", "Permissions"));
        assertThat(created.statusCode()).isEqualTo(201);
        var project = UUID.fromString(body(created).get("id").asString());
        var user = UUID.fromString(body(member.get("/api/auth/me")).get("id").asString());
        var role = UUID.randomUUID();
        jdbc.update("INSERT INTO roles VALUES (?, ?, 'Restricted', false)", role, project);
        jdbc.update("INSERT INTO project_members VALUES (?, ?, ?)", project, user, role);
        assertThat(member.get("/api/projects/" + project + "/board").statusCode()).isEqualTo(200);
        assertThat(creator.get("/api/projects/" + project + "/board").statusCode()).isEqualTo(200);
        member.csrf();
        assertError(member.post("/api/projects", Map.of("name", "Old API", "boardType", "BASIC")),
                400, "INVALID_REQUEST");
    }

    @Test
    void pollsChangesAcrossTwoSessionsAndRejectsAnExpiredSession() throws Exception {
        var owner = new Browser();
        var member = new Browser();
        owner.register(email());
        member.register(email());
        owner.csrf();
        var project = UUID.fromString(body(owner.post("/api/projects", Map.of("name", "Board"))).get("id").asString());
        var user = UUID.fromString(body(member.get("/api/auth/me")).get("id").asString());
        jdbc.update("""
                INSERT INTO project_members (project_id, user_id, role_id)
                SELECT project_id, ?, id FROM roles WHERE project_id = ? AND NOT has_all_permissions
                """, user, project);
        var path = "/api/projects/" + project;
        var board = path + "/board";
        var first = member.get(board);
        assertThat(first.statusCode()).isEqualTo(200);
        var tag = first.headers().firstValue("ETag").orElseThrow();
        assertThat(tag).startsWith("W/\"");
        assertThat(first.headers().firstValue("X-Board-Version")).contains("0");
        assertThat(first.headers().firstValue("Cache-Control")).contains("private, no-cache");
        var same = member.poll(board, tag);
        assertThat(same.statusCode()).isEqualTo(304);
        assertThat(same.body()).isEmpty();
        assertThat(same.headers().firstValue("ETag")).contains(tag);
        assertThat(same.headers().firstValue("X-Board-Version")).contains("0");
        assertThat(same.headers().firstValue("Cache-Control")).contains("private, no-cache");

        var task = owner.post(path + "/tasks", Map.of("title", "New task"));
        assertThat(task.statusCode()).isEqualTo(201);
        var changed = member.poll(board, tag);
        assertThat(changed.statusCode()).isEqualTo(200);
        assertThat(changed.headers().firstValue("X-Board-Version")).contains("1");
        assertThat(body(changed).at("/tasks/0/title").asString()).isEqualTo("New task");
        var next = changed.headers().firstValue("ETag").orElseThrow();
        assertThat(next).isNotEqualTo(tag);
        assertThat(member.poll(board, next).statusCode()).isEqualTo(304);

        member.csrf();
        assertThat(member.post("/api/auth/logout", Map.of()).statusCode()).isEqualTo(204);
        assertError(member.poll(board, next), 401, "UNAUTHORIZED");
    }

    private Map<String, String> registration(String email) {
        return Map.of("email", email, "name", "Name", "password", "Password123");
    }

    private String email() {
        return UUID.randomUUID() + "@example.com";
    }

    private URI url(String path) {
        return URI.create("http://127.0.0.1:" + port + path);
    }

    private JsonNode body(HttpResponse<String> response) {
        return json.readTree(response.body());
    }

    private void assertError(HttpResponse<String> response, int status, String code) {
        assertThat(response.statusCode()).as(response.body()).isEqualTo(status);
        assertThat(response.headers().firstValue("content-type").orElse("")).startsWith("application/json");
        assertThat(body(response).get("code").asString()).isEqualTo(code);
    }

    private class Browser {
        final CookieManager cookies = new CookieManager(null, CookiePolicy.ACCEPT_ALL);
        final HttpClient client = HttpClient.newBuilder().cookieHandler(cookies).connectTimeout(Duration.ofSeconds(10)).build();
        String token;

        void csrf() throws Exception {
            var response = get("/api/auth/csrf");
            assertThat(response.statusCode()).isEqualTo(200);
            assertThat(response.headers().firstValue("cache-control").orElse("")).contains("no-store");
            token = body(response).get("token").asString();
        }

        void register(String email) throws Exception {
            csrf();
            var response = post("/api/auth/register", registration(email));
            assertThat(response.statusCode()).as(response.body()).isEqualTo(201);
        }

        String sessionId() {
            return cookies.getCookieStore().getCookies().stream().filter(c -> c.getName().equals("SESSION_ID"))
                    .findFirst().orElseThrow().getValue();
        }

        HttpResponse<String> get(String path) throws Exception {
            return client.send(HttpRequest.newBuilder(url(path)).timeout(Duration.ofSeconds(15)).GET().build(),
                    HttpResponse.BodyHandlers.ofString());
        }

        HttpResponse<String> poll(String path, String tag) throws Exception {
            return client.send(HttpRequest.newBuilder(url(path)).timeout(Duration.ofSeconds(15))
                    .header("If-None-Match", tag).GET().build(), HttpResponse.BodyHandlers.ofString());
        }

        HttpResponse<String> post(String path, Object input) throws Exception {
            var request = HttpRequest.newBuilder(url(path)).timeout(Duration.ofSeconds(15))
                    .header("Content-Type", "application/json");
            if (token != null) {
                request.header("X-CSRF-Token", token);
            }
            return client.send(request.POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(input))).build(),
                    HttpResponse.BodyHandlers.ofString());
        }
    }
}
