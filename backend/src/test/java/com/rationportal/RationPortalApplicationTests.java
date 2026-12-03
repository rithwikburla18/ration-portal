package com.rationportal;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import com.rationportal.model.User;
import com.rationportal.repository.UserRepository;
import com.rationportal.security.JwtService;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = "app.jwt.secret=test-only-jwt-secret-123456789012345678901234567890")
@ActiveProfiles("test")
class RationPortalApplicationTests {
    @Autowired private MockMvc mvc;
    @Autowired private UserRepository users;
    @Autowired private JwtService jwt;

    @Test
    void applicationContextLoads() {
    }

    @Test
    void privateApiRequiresAuthenticationAndAdministratorRole() throws Exception {
        mvc.perform(get("/api/ration-cards/admin/pending")).andExpect(status().isUnauthorized());
        User citizen = new User();
        citizen.setEmail("security-fixture@example.test");
        citizen.setFullName("Security Test");
        citizen.setPasswordHash("unused-fixture-hash");
        citizen = users.save(citizen);
        String token = jwt.generateToken(citizen.getEmail(), "CITIZEN");
        mvc.perform(get("/api/ration-cards/admin/pending")
                .header("Authorization", "Bearer " + token)).andExpect(status().isForbidden());

        citizen.setStatus("DISABLED");
        users.save(citizen);
        mvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isUnauthorized());
    }
}
