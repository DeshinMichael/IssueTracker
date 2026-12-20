package ru.nsu.issuetracker;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.testcontainers.containers.GenericContainer;
import ru.nsu.issuetracker.history.recording.repository.HistoryRepository;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

@SpringBootTest(properties = {"spring.docker.compose.enabled=false", "issuetracker.local.enabled=false"})
class InvitationApiTest extends PostgresTestSupport {
    static final GenericContainer<?> SMTP = new GenericContainer<>(
            "axllent/mailpit@sha256:1f1a10999bb1ff72519f4d2693b1e08d878dd90f3beeb6abb5ecf1889f960721")
            .withExposedPorts(1025);

    @DynamicPropertySource
    static void smtp(DynamicPropertyRegistry properties) {
        SMTP.start();
        properties.add("spring.mail.host", SMTP::getHost);
        properties.add("spring.mail.port", () -> SMTP.getMappedPort(1025));
    }

    @Autowired WebApplicationContext context;
    @Autowired JdbcTemplate jdbc;
    @Autowired JsonMapper json;
    @MockitoSpyBean JavaMailSender mail;
    @MockitoSpyBean HistoryRepository history;
    MockMvc mvc;
    UUID owner;
    UUID guest;
    UUID project;
    UUID adminRole;
    String path;

    @BeforeEach
    void setup() throws Exception {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        owner = user();
        guest = user();
        var created = request(owner, post("/api/projects").contentType("application/json")
                .content("{\"name\":\"Project\"}"), 201);
        project = UUID.fromString(created.get("id").asString());
        adminRole = UUID.fromString(created.get("currentUserRole").get("id").asString());
        path = "/api/projects/" + project + "/invitations";
    }

    @Test
    void onlyRecipientCanJoinAndOnlyOnce() throws Exception {
        var id = invite();
        var token = token(1);
        var preview = mvc.perform(get(token)).andReturn().getResponse();
        assertThat(preview.getStatus()).isEqualTo(200);
        assertThat(preview.getHeader("Cache-Control")).contains("no-store");
        assertThat(preview.getContentAsString()).doesNotContain("email", "token", "invitedBy", "description");
        assertThat(mvc.perform(get("/api/invitations")).andReturn().getResponse().getStatus()).isEqualTo(401);
        assertThat(inbox()).hasSize(1);
        assertThat(inbox().get(0).get("id").asString()).isEqualTo(id);
        assertThat(inbox().toString()).doesNotContain("token");
        assertThat(list().get("deliveryStatus").asString()).isEqualTo("SENT");
        request(owner, post(token + "/accept"), 403);
        request(owner, post(byId(id) + "/decline"), 404);
        var joined = request(guest, post(byId(id) + "/accept"), 200);
        assertThat(joined.get("currentUserRole").get("name").asString()).isEqualTo("Участник");
        request(guest, post(token + "/accept"), 409);
        assertThat(inbox()).isEmpty();
        assertThat(jdbc.queryForObject("SELECT board_version FROM projects WHERE id = ?", Long.class, project)).isEqualTo(1);
        assertJoined(1);
        assertThat(send(owner, Map.of("email", email(guest)), 409).get("code").asString())
                .isEqualTo("MEMBER_ALREADY_EXISTS");
    }

    @Test
    void rejectsUnknownUsersDuplicatesAndPrivilegeEscalation() throws Exception {
        send(owner, Map.of("email", "bad"), 400);
        send(owner, Map.of("email", "unknown@example.org"), 404);
        send(owner, Map.of("email", email(guest), "roleId", UUID.randomUUID()), 404);
        var member = user();
        var role = jdbc.queryForObject("SELECT id FROM roles WHERE project_id = ? AND NOT has_all_permissions",
                UUID.class, project);
        jdbc.update("INSERT INTO project_members (project_id,user_id,role_id) VALUES (?,?,?)", project, member, role);
        send(member, Map.of("email", email(guest)), 403);
        jdbc.update("INSERT INTO permission_rules VALUES (?, 'INVITE_MEMBER', 'PROJECT', ?, '{}')", role, project);
        send(member, Map.of("email", email(guest), "roleId", adminRole), 403);
        assertThat(inbox()).isEmpty();
        invite();
        assertThat(send(owner, Map.of("email", email(guest)), 409).get("code").asString())
                .isEqualTo("INVITATION_ALREADY_EXISTS");
        assertThat(inbox()).hasSize(1);
    }

    @Test
    void declineNotifiesSenderAndDoesNotJoin() throws Exception {
        invite();
        request(guest, post(token(1) + "/decline"), 204);
        assertThat(message(2).getTo()).containsExactly(email(owner));
        assertThat(list().get("status").asString()).isEqualTo("DECLINED");
        assertJoined(0);
    }

    @Test
    void failedDeliveryCanBeRetriedAndRevoked() throws Exception {
        doThrow(new MailSendException("offline")).doCallRealMethod().when(mail).send(any(SimpleMailMessage.class));
        var failed = send(owner, Map.of("email", email(guest)), 201);
        assertThat(failed.get("deliveryStatus").asString()).isEqualTo("FAILED");
        var id = failed.get("id").asString();
        var original = token(1);
        assertThat(list().get("deliveryStatus").asString()).isEqualTo("FAILED");
        assertThat(inbox()).hasSize(1);
        var retried = request(owner, post(path + "/" + id + "/resend"), 200);
        assertThat(retried.get("deliveryStatus").asString()).isEqualTo("SENT");
        assertThat(list().get("deliveryStatus").asString()).isEqualTo("SENT");
        request(guest, get(original), 404);
        request(owner, delete(path + "/" + id), 204);
        request(guest, post(token(2) + "/accept"), 409);
        assertThat(request(guest, get(token(2)), 200).get("status").asString()).isEqualTo("REVOKED");
        assertThat(inbox()).isEmpty();
        assertJoined(0);
    }

    @Test
    void expiredInvitationCanBeReplaced() throws Exception {
        var id = invite();
        jdbc.update("""
                UPDATE project_invitations SET created_at = created_at - interval '8 days',
                    expires_at = expires_at - interval '8 days' WHERE project_id = ?
                """, project);
        assertThat(inbox()).isEmpty();
        assertThat(list().get("status").asString()).isEqualTo("EXPIRED");
        request(guest, post(byId(id) + "/accept"), 409);
        request(owner, post(path + "/" + id + "/resend"), 409);
        assertThat(invite()).isNotEqualTo(id);
    }

    @Test
    void managerCannotRevokeOrResendOutsideProject() throws Exception {
        var id = invite();
        var other = request(owner, post("/api/projects").contentType("application/json")
                .content("{\"name\":\"Other\"}"), 201).get("id").asString();
        var foreign = "/api/projects/" + other + "/invitations/" + id;
        request(owner, delete(foreign), 404);
        request(owner, post(foreign + "/resend"), 404);
        request(guest, get(path), 404);
        assertThat(request(owner, get(path + "?status=REVOKED"), 200).get("items")).isEmpty();
        assertThat(inbox()).hasSize(1);
    }

    @Test
    void failedHistoryRollsBackAcceptance() throws Exception {
        var id = invite();
        doThrow(new IllegalStateException("rollback")).when(history).append(any());
        request(guest, post(byId(id) + "/accept"), 500);
        assertJoined(0);
        assertThat(inbox()).hasSize(1);
    }

    @Test
    void concurrentResponsesCreateOneMembershipAndOneEvent() throws Exception {
        var id = send(owner, Map.of("email", email(guest), "roleId", adminRole), 201).get("id").asString();
        var link = token(1);
        var barrier = new CyclicBarrier(2);
        try (var pool = Executors.newFixedThreadPool(2)) {
            var a = pool.submit(() -> accept(link, barrier));
            var b = pool.submit(() -> accept(byId(id), barrier));
            assertThat(List.of(a.get(15, TimeUnit.SECONDS), b.get(15, TimeUnit.SECONDS)))
                    .containsExactlyInAnyOrder(200, 409);
        }
        assertJoined(1);
        assertThat(jdbc.queryForObject("SELECT role_id FROM project_members WHERE project_id = ? AND user_id = ?",
                UUID.class, project, guest)).isEqualTo(adminRole);
    }

    private int accept(String url, CyclicBarrier barrier) throws Exception {
        barrier.await(10, TimeUnit.SECONDS);
        return mvc.perform(as(guest, post(url + "/accept"))).andReturn().getResponse().getStatus();
    }

    private void assertJoined(int count) {
        assertThat(jdbc.queryForObject("SELECT count(*) FROM project_members WHERE project_id = ? AND user_id = ?",
                Integer.class, project, guest)).isEqualTo(count);
        assertThat(jdbc.queryForObject("""
                SELECT count(*) FROM activity_events WHERE project_id = ? AND actor_id = ? AND event_type = 'MEMBER_JOINED'
                """, Integer.class, project, guest)).isEqualTo(count);
    }

    private String invite() throws Exception {
        return send(owner, Map.of("email", " " + email(guest).toUpperCase() + " "), 201).get("id").asString();
    }

    private JsonNode send(UUID actor, Map<String, ?> data, int status) throws Exception {
        return request(actor, post(path).contentType("application/json").content(json.writeValueAsString(data)), status);
    }

    private JsonNode inbox() throws Exception {
        return request(guest, get("/api/invitations"), 200).get("items");
    }

    private JsonNode list() throws Exception {
        return request(owner, get(path), 200).get("items").get(0);
    }

    private String byId(String id) { return "/api/invitations/by-id/" + id; }

    private SimpleMailMessage message(int count) {
        var captor = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mail, times(count)).send(captor.capture());
        return captor.getValue();
    }

    private String token(int count) {
        var message = message(count);
        assertThat(message.getTo()).containsExactly(email(guest));
        var text = message.getText();
        return "/api" + text.substring(text.indexOf("/invitations/"));
    }

    private UUID user() {
        var id = UUID.randomUUID();
        jdbc.update("INSERT INTO users (id, display_name, email, password_hash) VALUES (?, 'User', ?, 'hash')",
                id, email(id));
        return id;
    }

    private String email(UUID id) { return id + "@example.com"; }

    private MockHttpServletRequestBuilder as(UUID actor, MockHttpServletRequestBuilder request) {
        var auth = UsernamePasswordAuthenticationToken.authenticated(actor, null, List.of());
        return request.with(authentication(auth)).with(csrf().asHeader());
    }

    private JsonNode request(UUID actor, MockHttpServletRequestBuilder request, int status) throws Exception {
        var response = mvc.perform(as(actor, request)).andReturn().getResponse();
        var body = response.getContentAsString(StandardCharsets.UTF_8);
        assertThat(response.getStatus()).as(body).isEqualTo(status);
        return json.readTree(body);
    }
}
