package sn.parkimarket.common.security;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@WebMvcTest(controllers = SecurityConfigTest.ProbeController.class)
@Import({SecurityConfig.class, SecurityConfigTest.ProbeController.class})
@TestPropertySource(properties = "app.cors.allowed-origins=http://localhost:4200")
class SecurityConfigTest {

    @Autowired
    private MockMvc mvc;

    @Test
    void sec03_publicRoutesAreOpen() throws Exception {
        mvc.perform(get("/api/v1/public/probe")).andExpect(status().isOk());
    }

    @Test
    void sec03_otherRoutesAreClosedWithAProblemDetail() throws Exception {
        mvc.perform(get("/api/v1/me/probe"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @Test
    @WithMockUser(roles = "CLIENT")
    void sec03_missingRoleIsForbidden() throws Exception {
        mvc.perform(get("/api/v1/admin/probe"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    @Test
    void sec08_corsAcceptsTheFrontendOrigin() throws Exception {
        mvc.perform(options("/api/v1/public/probe")
                        .header(HttpHeaders.ORIGIN, "http://localhost:4200")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, "http://localhost:4200"));
    }

    @Test
    void sec08_corsRejectsAnyOtherOrigin() throws Exception {
        mvc.perform(options("/api/v1/public/probe")
                        .header(HttpHeaders.ORIGIN, "https://example.org")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET"))
                .andExpect(status().isForbidden());
    }

    @RestController
    static class ProbeController {

        @GetMapping({"/api/v1/public/probe", "/api/v1/me/probe"})
        String probe() {
            return "ok";
        }

        @GetMapping("/api/v1/admin/probe")
        @PreAuthorize("hasRole('ADMIN')")
        String adminProbe() {
            return "ok";
        }
    }
}
