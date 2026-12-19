package com.smartfinagent.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class SecurityAndApiIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private RateLimiterService rateLimiterService;

    @BeforeEach
    void resetLimiter() {
        rateLimiterService.reset();
    }

    @Test
    void actuatorHealthAndLivenessEndpointsArePublicAndSafe() throws Exception {
        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"))
                .andExpect(jsonPath("$.components").doesNotExist());

        mockMvc.perform(get("/actuator/health/liveness"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));

        mockMvc.perform(get("/actuator/health/readiness"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
    }

    @Test
    void unauthenticatedRequestsToProtectedEndpointsReturn401JsonWithSecurityHeaders() throws Exception {
        for (String path : new String[]{
                "/api/expenses",
                "/api/analytics/monthly",
                "/api/budgets",
                "/api/confirmations/pending",
                "/api/chat"
        }) {
            if ("/api/chat".equals(path)) {
                mockMvc.perform(post(path).contentType(MediaType.APPLICATION_JSON).content("{\"message\":\"hi\"}"))
                        .andExpect(status().isUnauthorized())
                        .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                        .andExpect(header().string("X-Frame-Options", "DENY"))
                        .andExpect(jsonPath("$.status").value(401));
            } else {
                mockMvc.perform(get(path))
                        .andExpect(status().isUnauthorized())
                        .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                        .andExpect(header().string("X-Frame-Options", "DENY"))
                        .andExpect(jsonPath("$.status").value(401));
            }
        }
    }

    @Test
    void authLifecycle_registerDuplicateLoginRefreshRotationReuseDetectionAndLogout() throws Exception {
        String registerPayload = """
                {"email":"Alice@Example.com","password":"StrongPassword123!","displayName":"Alice"}
                """;
        MvcResult regResult = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registerPayload))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.refreshToken").isNotEmpty())
                .andExpect(jsonPath("$.user.email").value("alice@example.com"))
                .andExpect(jsonPath("$.user.passwordHash").doesNotExist())
                .andReturn();

        JsonNode regJson = objectMapper.readTree(regResult.getResponse().getContentAsString());
        String refreshToken1 = regJson.get("refreshToken").asText();

        // Duplicate email -> 409
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registerPayload))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409));

        // Wrong password -> 401
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"alice@example.com\",\"password\":\"WrongPassword!\"}"))
                .andExpect(status().isUnauthorized());

        // Valid login -> 200
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"alice@example.com\",\"password\":\"StrongPassword123!\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty());

        // Refresh rotates token1 -> token2
        MvcResult refreshResult = mockMvc.perform(post("/api/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + refreshToken1 + "\"}"))
                .andExpect(status().isOk())
                .andReturn();
        String refreshToken2 = objectMapper.readTree(refreshResult.getResponse().getContentAsString())
                .get("refreshToken").asText();
        assertThat(refreshToken2).isNotEqualTo(refreshToken1);

        // Reuse of revoked token1 -> 401 and revokes token2 as theft protection!
        mockMvc.perform(post("/api/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + refreshToken1 + "\"}"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + refreshToken2 + "\"}"))
                .andExpect(status().isUnauthorized());

        // Logout revokes token cleanly
        MvcResult loginAgain = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"alice@example.com\",\"password\":\"StrongPassword123!\"}"))
                .andExpect(status().isOk())
                .andReturn();
        String refreshToken3 = objectMapper.readTree(loginAgain.getResponse().getContentAsString())
                .get("refreshToken").asText();

        mockMvc.perform(post("/api/auth/logout")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + refreshToken3 + "\"}"))
                .andExpect(status().isNoContent());

        mockMvc.perform(post("/api/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + refreshToken3 + "\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void protectedDomainApis_enforceOwnershipIdorProtectionSafeDeleteAndValidation() throws Exception {
        String tokenA = registerAndGetAccessToken("usera@example.com", "User A");
        String tokenB = registerAndGetAccessToken("userb@example.com", "User B");

        // Validation failure returns structured 400
        mockMvc.perform(post("/api/expenses")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amount\":-5,\"category\":\"FOOD\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.amount").exists());

        // User A creates an expense
        MvcResult createdExpense = mockMvc.perform(post("/api/expenses")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"amount":500,"category":"FOOD","merchant":"Swiggy","expenseDate":"2026-12-10"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.amount").value(500.00))
                .andReturn();
        String expenseId = objectMapper.readTree(createdExpense.getResponse().getContentAsString())
                .get("id").asText();

        // User B cannot read, update, or delete User A's expense (IDOR protection)
        mockMvc.perform(get("/api/expenses/" + expenseId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenB))
                .andExpect(status().isNotFound());
        mockMvc.perform(put("/api/expenses/" + expenseId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenB)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"amount":1,"category":"FOOD","merchant":"Hacked","expenseDate":"2026-12-10"}
                                """))
                .andExpect(status().isNotFound());
        mockMvc.perform(delete("/api/expenses/" + expenseId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenB))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/expenses")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenB))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isEmpty());

        // User A updates expense and verifies analytics
        mockMvc.perform(put("/api/expenses/" + expenseId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"amount":600,"category":"FOOD","merchant":"Swiggy","expenseDate":"2026-12-10"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.amount").value(600.00));

        mockMvc.perform(get("/api/analytics/monthly?year=2026&month=12")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalSpent").value(600.00));

        // User A creates budget, checks duplicate, utilization, and deduplicated alerts
        MvcResult budgetResult = mockMvc.perform(post("/api/budgets")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"category":"FOOD","monthlyLimit":1000,"year":2026,"month":12}
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        String budgetId = objectMapper.readTree(budgetResult.getResponse().getContentAsString())
                .get("id").asText();

        // User B cannot view User A's budget
        mockMvc.perform(get("/api/budgets/" + budgetId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenB))
                .andExpect(status().isNotFound());

        mockMvc.perform(post("/api/budgets/alerts/check?year=2026&month=12")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.newlyTriggeredAlerts.length()").value(1));
        mockMvc.perform(post("/api/budgets/alerts/check?year=2026&month=12")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.newlyTriggeredAlerts.length()").value(0));

        // DELETE /api/expenses/{id} returns 202 confirmation challenge; record NOT deleted yet!
        MvcResult deleteChallengeResult = mockMvc.perform(delete("/api/expenses/" + expenseId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.confirmationId").isNotEmpty())
                .andExpect(jsonPath("$.confirmationToken").isNotEmpty())
                .andReturn();
        JsonNode challengeJson = objectMapper.readTree(deleteChallengeResult.getResponse().getContentAsString());
        String confirmationId = challengeJson.get("confirmationId").asText();
        String confirmationToken = challengeJson.get("confirmationToken").asText();

        mockMvc.perform(get("/api/expenses/" + expenseId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
                .andExpect(status().isOk());

        // User B cannot confirm User A's deletion
        mockMvc.perform(post("/api/confirmations/" + confirmationId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenB)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"confirmationToken\":\"" + confirmationToken + "\"}"))
                .andExpect(status().isNotFound());

        // User A confirms deletion -> 200 and record gone
        mockMvc.perform(post("/api/confirmations/" + confirmationId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"confirmationToken\":\"" + confirmationToken + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CONSUMED"));

        mockMvc.perform(get("/api/expenses/" + expenseId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
                .andExpect(status().isNotFound());

        // Replay -> 409 Conflict
        mockMvc.perform(post("/api/confirmations/" + confirmationId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"confirmationToken\":\"" + confirmationToken + "\"}"))
                .andExpect(status().isConflict());
    }

    private String registerAndGetAccessToken(String email, String displayName) throws Exception {
        String payload = """
                {"email":"%s","password":"StrongPassword123!","displayName":"%s"}
                """.formatted(email, displayName);
        MvcResult result = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("accessToken").asText();
    }
}
