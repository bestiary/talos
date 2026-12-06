package ua.talos;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
class IamIntegrationTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>(
            DockerImageName.parse("postgis/postgis:16-3.4-alpine").asCompatibleSubstituteFor("postgres")
    );

    @DynamicPropertySource
    static void registerStorage(DynamicPropertyRegistry registry) throws Exception {
        Path tempStorage = Files.createTempDirectory("talos-test-storage-");
        registry.add("talos.storage.root-dir", () -> tempStorage.toAbsolutePath().toString());
    }

    @Autowired
    MockMvc mockMvc;

    @Autowired
    ObjectMapper objectMapper;

    @Test
    void healthEndpointReportsPostgisAndSeededSeats() throws Exception {
        mockMvc.perform(get("/api/v1/system/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.product").value("TALOS"))
                .andExpect(jsonPath("$.status").value("OK"))
                .andExpect(jsonPath("$.postgisVersion").isNotEmpty())
                .andExpect(jsonPath("$.totalSeats").value(32));
    }

    @Test
    void fullAuthRbacSeatManagementAndAuditFlow() throws Exception {
        // 1. Public auth config exposes quick-seat options
        mockMvc.perform(get("/api/v1/iam/auth/config"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.quickSeatLoginEnabled").value(true))
                .andExpect(jsonPath("$.quickSeats.length()").value(32));

        // 2. Unauthenticated access to protected API returns 401 JSON
        mockMvc.perform(get("/api/v1/iam/users"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));

        // 3. Login as ADMIN via credentials + seat WS-01
        MvcResult adminLogin = mockMvc.perform(post("/api/v1/iam/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username":"admin","password":"talos-admin","seatCode":"WS-01"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.actor.username").value("admin"))
                .andExpect(jsonPath("$.actor.activeRole").value("ADMIN"))
                .andExpect(jsonPath("$.actor.seatCode").value("WS-01"))
                .andReturn();

        String adminToken = objectMapper.readTree(adminLogin.getResponse().getContentAsString())
                .get("token").asText();
        assertThat(adminToken).isNotBlank();

        // 4. Quick seat login as cadet WS-05 (SUB_UNIT_OPERATOR)
        MvcResult cadetLogin = mockMvc.perform(post("/api/v1/iam/auth/quick-seat")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"seatCode":"WS-05"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.actor.activeRole").value("SUB_UNIT_OPERATOR"))
                .andExpect(jsonPath("$.actor.seatCode").value("WS-05"))
                .andReturn();

        String cadetToken = objectMapper.readTree(cadetLogin.getResponse().getContentAsString())
                .get("token").asText();

        // 5. SUB_UNIT_OPERATOR cannot list users or read audit log (403)
        mockMvc.perform(get("/api/v1/iam/users")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + cadetToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/v1/iam/audit")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + cadetToken))
                .andExpect(status().isForbidden());

        // 6. EXCON cannot escalate preview role to ADMIN
        MvcResult exconLogin = mockMvc.perform(post("/api/v1/iam/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username":"excon","password":"talos-excon","seatCode":"WS-02"}
                                """))
                .andExpect(status().isOk())
                .andReturn();
        String exconToken = objectMapper.readTree(exconLogin.getResponse().getContentAsString())
                .get("token").asText();

        mockMvc.perform(post("/api/v1/iam/auth/switch-role")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + exconToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"targetRole":"ADMIN"}
                                """))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ROLE_ESCALATION_FORBIDDEN"));

        mockMvc.perform(post("/api/v1/iam/auth/switch-role")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + exconToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"targetRole":"BLUE_COMMANDER"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.activeRole").value("BLUE_COMMANDER"));

        // 7. ADMIN creates a user and then disables them; disabled user session is immediately revoked
        MvcResult createdUserResult = mockMvc.perform(post("/api/v1/iam/users")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username":"cadet01","displayName":"Курсант Іваненко","password":"secret123","role":"SUB_UNIT_OPERATOR"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.username").value("cadet01"))
                .andReturn();

        String createdUserId = objectMapper.readTree(createdUserResult.getResponse().getContentAsString())
                .get("id").asText();

        MvcResult cadetUserLogin = mockMvc.perform(post("/api/v1/iam/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username":"cadet01","password":"secret123"}
                                """))
                .andExpect(status().isOk())
                .andReturn();
        String cadetUserToken = objectMapper.readTree(cadetUserLogin.getResponse().getContentAsString())
                .get("token").asText();

        mockMvc.perform(patch("/api/v1/iam/users/" + createdUserId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"active":false}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false));

        mockMvc.perform(get("/api/v1/iam/auth/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + cadetUserToken))
                .andExpect(status().isUnauthorized());

        // 8. Audit log captured all actions
        MvcResult auditResult = mockMvc.perform(get("/api/v1/iam/audit?size=20")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode auditJson = objectMapper.readTree(auditResult.getResponse().getContentAsString());
        assertThat(auditJson.get("totalElements").asLong()).isGreaterThanOrEqualTo(5);
    }
}
