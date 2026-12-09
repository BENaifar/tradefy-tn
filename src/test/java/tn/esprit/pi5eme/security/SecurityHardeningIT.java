package tn.esprit.pi5eme.security;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.MockMvc;

import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** CORS is limited to configured origins, frames are denied, and developer tools exist only when enabled. */
class SecurityHardeningIT {

    private static final String FRONTEND = "http://localhost:4200";
    private static final String OTHER_SITE = "https://evil.example";

    @Nested
    @SpringBootTest
    @AutoConfigureMockMvc
    class Defaults {
        @Autowired MockMvc mvc;

        @Test
        void preflightFromTheFrontendIsAllowedWithoutCredentials() throws Exception {
            mvc.perform(options("/api/portfolio/trades")
                            .header(HttpHeaders.ORIGIN, FRONTEND)
                            .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST")
                            .header(HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS, "Authorization, Content-Type"))
                    .andExpect(status().isOk())
                    .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, FRONTEND))
                    .andExpect(header().doesNotExist(HttpHeaders.ACCESS_CONTROL_ALLOW_CREDENTIALS));
        }

        @Test
        void otherWebsitesAreRefused() throws Exception {
            mvc.perform(options("/api/portfolio/trades")
                            .header(HttpHeaders.ORIGIN, OTHER_SITE)
                            .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST"))
                    .andExpect(status().isForbidden())
                    .andExpect(header().doesNotExist(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN));
            // Not only preflights: an actual cross-site request is refused too, even with a valid login.
            mvc.perform(get("/api/market/status").header(HttpHeaders.ORIGIN, OTHER_SITE).with(user("u@example.test")))
                    .andExpect(status().isForbidden());
        }

        @Test
        void pagesMayNotBeFramed() throws Exception {
            mvc.perform(get("/api/market/status").with(user("u@example.test")))
                    .andExpect(status().isOk())
                    .andExpect(header().string("X-Frame-Options", "DENY"));
        }

        @Test
        void developerToolsAreClosed() throws Exception {
            mvc.perform(get("/h2-console/")).andExpect(status().isUnauthorized());
            mvc.perform(get("/ws-test.html")).andExpect(status().isUnauthorized());
            mvc.perform(get("/h2-console/").with(user("u@example.test"))).andExpect(status().isForbidden());
        }
    }

    @Nested
    @SpringBootTest(properties = {"app.security.dev-tools-enabled=true", "spring.h2.console.enabled=true"})
    @AutoConfigureMockMvc
    class LocalDevTools {
        @Autowired MockMvc mvc;

        @Test
        void developerToolsAreReachableAndOnlySameOriginFramesAllowed() throws Exception {
            mvc.perform(get("/ws-test.html"))
                    .andExpect(status().isOk())
                    .andExpect(header().string("X-Frame-Options", "SAMEORIGIN"));
            int h2 = mvc.perform(get("/h2-console/")).andReturn().getResponse().getStatus();
            assertNotEquals(401, h2, "the H2 console is not behind login in the local sandbox");
            assertNotEquals(403, h2);
        }
    }
}
