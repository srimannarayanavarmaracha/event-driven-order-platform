package com.srimannarayana.commerce.gateway;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import jakarta.servlet.http.Cookie;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.web.FilterChainProxy;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

@SpringBootTest(properties = {
    "security.operator.username=test-operator",
    "security.operator.password=test-password-long-enough"
})
class ApiGatewayApplicationTests {
    @Autowired
    private WebApplicationContext context;

    @Autowired
    @Qualifier("springSecurityFilterChain")
    private FilterChainProxy springSecurityFilterChain;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
            .addFilters(springSecurityFilterChain)
            .build();
    }

    @Test
    void healthEndpointIsPublic() throws Exception {
        mockMvc.perform(get("/actuator/health")).andExpect(status().isOk());
    }

    @Test
    void operationalEndpointsRequireAuthentication() throws Exception {
        mockMvc.perform(get("/actuator/info")).andExpect(status().isUnauthorized());
    }

    @Test
    void validOperatorCanAccessOperationalEndpoints() throws Exception {
        mockMvc.perform(get("/actuator/info").header("Authorization", basicAuthorization()))
            .andExpect(status().isOk());
    }

    @Test
    void csrfTokenEndpointRequiresOperatorAuthentication() throws Exception {
        mockMvc.perform(get("/api/csrf")).andExpect(status().isUnauthorized());
    }

    @Test
    void authenticatedOperatorReceivesCsrfCookieAndToken() throws Exception {
        mockMvc.perform(get("/api/csrf").header("Authorization", basicAuthorization()))
            .andExpect(status().isOk())
            .andExpect(cookie().exists("XSRF-TOKEN"))
            .andExpect(jsonPath("$.token").isNotEmpty());
    }

    @Test
    void unsafeRequestsWithoutCsrfTokenAreForbidden() throws Exception {
        mockMvc.perform(post("/api/csrf").header("Authorization", basicAuthorization()))
            .andExpect(status().isForbidden());
    }

    @Test
    void validCsrfCookieAndHeaderPassCsrfValidation() throws Exception {
        MvcResult tokenResponse = mockMvc.perform(get("/api/csrf")
                .header("Authorization", basicAuthorization()))
            .andExpect(status().isOk())
            .andReturn();
        Cookie csrfCookie = tokenResponse.getResponse().getCookie("XSRF-TOKEN");
        String token = new com.fasterxml.jackson.databind.ObjectMapper()
            .readTree(tokenResponse.getResponse().getContentAsString())
            .get("token").asText();

        mockMvc.perform(post("/api/csrf")
                .header("Authorization", basicAuthorization())
                .header("X-XSRF-TOKEN", token)
                .cookie(csrfCookie))
            .andExpect(status().isMethodNotAllowed());
    }

    private String basicAuthorization() {
        String credentials = Base64.getEncoder().encodeToString(
            "test-operator:test-password-long-enough".getBytes(StandardCharsets.UTF_8));
        return "Basic " + credentials;
    }
}
