package tn.esprit.pi5eme;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;
import tn.esprit.pi5eme.dto.LoginRequest;
import tn.esprit.pi5eme.dto.RefreshTokenRequest;
import tn.esprit.pi5eme.dto.RegisterRequest;
import tn.esprit.pi5eme.dto.ResetPasswordRequest;
import tn.esprit.pi5eme.entity.Role;
import tn.esprit.pi5eme.entity.User;
import tn.esprit.pi5eme.repository.UserRepository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AuthRobustnessAndResetTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Test
    @DisplayName("Login accepts seeded old account with spaces and uppercase email, issues JWT, refreshes, and logs out")
    void testLoginCaseInsensitiveAndWhitespaceWithRoleCheck() throws Exception {
        LoginRequest req = LoginRequest.builder()
                .email("  USER@ESPRIT.TN  ")
                .password("User@123456")
                .build();

        MvcResult loginResult = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.token").isNotEmpty())
                .andExpect(jsonPath("$.data.refreshToken").isNotEmpty())
                .andExpect(jsonPath("$.data.user.role").value("ROLE_USER"))
                .andReturn();

        JsonNode data = objectMapper.readTree(loginResult.getResponse().getContentAsString()).get("data");
        String accessToken = data.get("token").asText();
        String refreshToken = data.get("refreshToken").asText();

        mockMvc.perform(get("/api/users/me")
                        .header("Authorization", "Bearer " + accessToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.email").value("user@esprit.tn"));

        // ROLE_USER must be denied admin endpoints
        mockMvc.perform(get("/api/users")
                        .header("Authorization", "Bearer " + accessToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new RefreshTokenRequest(refreshToken))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.token").isNotEmpty());

        mockMvc.perform(post("/api/auth/logout")
                        .header("Authorization", "Bearer " + accessToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
    }

    @Test
    @DisplayName("Legacy account stored with mixed-case email in DB still authenticates and loads /api/users/me")
    void testLegacyMixedCaseDatabaseEmailAuthenticates() throws Exception {
        User legacy = userRepository.save(User.builder()
                .firstName("Legacy")
                .lastName("Trader")
                .email("Legacy.Trader@Esprit.TN")
                .password(passwordEncoder.encode("Legacy@123456"))
                .role(Role.ROLE_USER)
                .enabled(true)
                .accountNonLocked(true)
                .build());
        assertThat(legacy.getId()).isNotNull();

        LoginRequest req = LoginRequest.builder()
                .email("legacy.trader@esprit.tn")
                .password("Legacy@123456")
                .build();

        MvcResult loginResult = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.token").isNotEmpty())
                .andReturn();

        String token = objectMapper.readTree(loginResult.getResponse().getContentAsString())
                .get("data").get("token").asText();

        mockMvc.perform(get("/api/users/me")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.email").value("Legacy.Trader@Esprit.TN"));
    }

    @Test
    @DisplayName("Wrong password and nonexistent email both fail cleanly with 401 Invalid email or password")
    void testInvalidCredentialsRejected() throws Exception {
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginRequest("user@esprit.tn", "Wrong@123456"))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Invalid email or password"));

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginRequest("doesnotexist@esprit.tn", "User@123456"))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Invalid email or password"));
    }

    @Test
    @DisplayName("New user can register and immediately log in")
    void testNewUserRegistrationAndLogin() throws Exception {
        RegisterRequest reg = RegisterRequest.builder()
                .firstName("Nadia")
                .lastName("Ben Salem")
                .email("  Nadia.Trader@Esprit.TN ")
                .password("Nadia@123456")
                .build();

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(reg)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.email").value("nadia.trader@esprit.tn"))
                .andExpect(jsonPath("$.data.role").value("ROLE_USER"));

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginRequest("nadia.trader@esprit.tn", "Nadia@123456"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.token").isNotEmpty());
    }

    @Test
    @DisplayName("Admin can generate secure password reset link for forgotten old account without exposing public endpoint")
    void testAdminGeneratedPasswordResetLinkRestoresOldAccount() throws Exception {
        User oldUser = userRepository.save(User.builder()
                .firstName("Yasmine")
                .lastName("Tebib")
                .email("old.member@esprit.tn")
                .password(passwordEncoder.encode("Forgotten@123"))
                .role(Role.ROLE_USER)
                .enabled(true)
                .accountNonLocked(true)
                .build());

        // User login as admin
        MvcResult adminLogin = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginRequest("admin@esprit.tn", "Admin@123456"))))
                .andExpect(status().isOk())
                .andReturn();
        String adminToken = objectMapper.readTree(adminLogin.getResponse().getContentAsString())
                .get("data").get("token").asText();

        // Non-admin cannot issue reset link
        MvcResult userLogin = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginRequest("user@esprit.tn", "User@123456"))))
                .andExpect(status().isOk())
                .andReturn();
        String userToken = objectMapper.readTree(userLogin.getResponse().getContentAsString())
                .get("data").get("token").asText();

        mockMvc.perform(post("/api/users/" + oldUser.getId() + "/password-reset-link")
                        .header("Authorization", "Bearer " + userToken))
                .andExpect(status().isForbidden());

        // Admin issues reset link
        MvcResult linkRes = mockMvc.perform(post("/api/users/" + oldUser.getId() + "/password-reset-link")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.token").isNotEmpty())
                .andExpect(jsonPath("$.data.resetUrl").isNotEmpty())
                .andReturn();

        String resetToken = objectMapper.readTree(linkRes.getResponse().getContentAsString())
                .get("data").get("token").asText();

        // Old password must still remain valid until user completes reset
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginRequest("old.member@esprit.tn", "Forgotten@123"))))
                .andExpect(status().isOk());

        // User completes reset via /api/auth/reset-password
        ResetPasswordRequest resetReq = ResetPasswordRequest.builder()
                .token(" " + resetToken + " ")
                .newPassword("Restored@123456")
                .confirmPassword("Restored@123456")
                .build();

        mockMvc.perform(post("/api/auth/reset-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(resetReq)))
                .andExpect(status().isOk());

        // Login works with new password
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginRequest("old.member@esprit.tn", "Restored@123456"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.token").isNotEmpty());
    }
}
