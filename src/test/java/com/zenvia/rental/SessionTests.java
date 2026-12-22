package com.zenvia.rental;

import com.zenvia.rental.user.entity.User;
import com.zenvia.rental.user.enums.Role;
import com.zenvia.rental.user.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@ActiveProfiles("test")
@AutoConfigureMockMvc
class SessionTests {
    private static final String PASSWORD = "Example password 42";

    @Autowired MockMvc mvc;
    @Autowired UserRepository users;
    @Autowired PasswordEncoder encoder;
    @Autowired JdbcTemplate jdbc;

    @ParameterizedTest
    @CsvSource({"CUSTOMER,customer", "SHOP_OWNER,owner", "ADMIN,admin"})
    void loginRestrictsDashboardAndLogoutEndsSession(Role role, String path) throws Exception {
        String email = path + "-session@example.org";
        users.saveAndFlush(new User("Example", email, encoder.encode(PASSWORD), "9876543210", role));
        var result = mvc.perform(post("/login").with(csrf())
                        .param("email", email.toUpperCase(java.util.Locale.ROOT)).param("password", PASSWORD))
                .andExpect(redirectedUrl("/dashboard")).andReturn();
        var session = (MockHttpSession) result.getRequest().getSession(false);
        String dashboard = "/" + path + "/dashboard";
        mvc.perform(get("/dashboard").session(session)).andExpect(redirectedUrl(dashboard));
        mvc.perform(get(dashboard).session(session)).andExpect(status().isOk())
                .andExpect(view().name("dashboard"));
        for (String other : new String[]{"customer", "owner", "admin"}) {
            if (!other.equals(path)) {
                mvc.perform(get("/" + other + "/dashboard").session(session))
                        .andExpect(status().isForbidden());
            }
        }
        mvc.perform(post("/logout").session(session)).andExpect(status().isForbidden());
        mvc.perform(post("/logout").session(session).with(csrf())).andExpect(redirectedUrl("/login?logout"));
        assertTrue(session.isInvalid());
    }

    @Test
    void anonymousRequestsAndMissingCsrfAreBlocked() throws Exception {
        mvc.perform(get("/owner/dashboard")).andExpect(redirectedUrl("/login"));
        mvc.perform(post("/login")).andExpect(status().isForbidden());
    }

    @Test
    void wrongPasswordAndDisabledAccountFailIdentically() throws Exception {
        String email = "disabled@example.org";
        users.saveAndFlush(new User("Example", email, encoder.encode(PASSWORD), null, Role.CUSTOMER));
        mvc.perform(post("/login").with(csrf()).param("email", email).param("password", "wrong"))
                .andExpect(redirectedUrl("/login?error"));
        jdbc.update("UPDATE users SET enabled = false WHERE email = ?", email);
        mvc.perform(post("/login").with(csrf()).param("email", email).param("password", PASSWORD))
                .andExpect(redirectedUrl("/login?error"));
    }
}
