package ru.nsu.issuetracker;

import java.util.UUID;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.context.WebApplicationContext;
import ru.nsu.issuetracker.security.CurrentUser;
import ru.nsu.issuetracker.security.local.LocalUserInitializer;
import ru.nsu.issuetracker.security.local.LocalUserProperties;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "issuetracker.local.enabled=true",
        "issuetracker.local.user-id=00000000-0000-0000-0000-000000000123"
})
@Import(LocalModeTest.Probe.class)
class LocalModeTest extends PostgresTestSupport {
    @Autowired WebApplicationContext context;
    @Autowired LocalUserInitializer initializer;
    @Autowired JdbcTemplate jdbc;
    @Value("${local.server.port}") int port;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    @Test
    void repeatedInitializationDoesNotDuplicateUser() {
        initializer.run(new DefaultApplicationArguments());
        initializer.run(new DefaultApplicationArguments());
        assertThat(jdbc.queryForObject("SELECT count(*) FROM users WHERE id = ?", Long.class,
                UUID.fromString("00000000-0000-0000-0000-000000000123"))).isEqualTo(1L);
    }

    @Test
    void localRequestsUseConfiguredUserIncludingPost() throws Exception {
        mvc.perform(get("/api/probe"))
                .andExpect(status().isOk())
                .andExpect(content().string("00000000-0000-0000-0000-000000000123"));
        mvc.perform(post("/api/probe").header("X-User-Id", UUID.randomUUID()))
                .andExpect(status().isOk())
                .andExpect(content().string("00000000-0000-0000-0000-000000000123"));
    }

    @Test
    void remoteRequestsCannotUseLocalMode() throws Exception {
        mvc.perform(get("/api/probe").with(request -> {
            request.setRemoteAddr("192.0.2.10");
            request.addHeader("X-Forwarded-For", "127.0.0.1");
            return request;
        })).andExpect(status().isUnauthorized());
    }

    @Test
    void localModeDoesNotBypassAuthenticationOrCsrfOnAuthEndpoints() throws Exception {
        mvc.perform(get("/api/auth/me")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/auth/register").contentType("application/json")
                        .content("{\"email\":\"local@example.com\",\"name\":\"Local\",\"password\":\"Password123\"}"))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/auth/csrf")).andExpect(status().isOk());
    }

    @Test
    void missingApiRouteKeepsNotFoundStatus() throws Exception {
        try (var client = HttpClient.newHttpClient()) {
            var request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/api/missing")).build();
            assertThat(client.send(request, HttpResponse.BodyHandlers.discarding()).statusCode()).isEqualTo(404);
        }
    }

    @Test
    void localModeRequiresUserId() {
        assertThatThrownBy(() -> new LocalUserProperties(true, null))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @RestController
    static class Probe {
        private final CurrentUser currentUser;

        Probe(CurrentUser currentUser) {
            this.currentUser = currentUser;
        }

        @GetMapping("/api/probe")
        String get() {
            return currentUser.id().toString();
        }

        @PostMapping("/api/probe")
        String post() {
            return currentUser.id().toString();
        }
    }
}
