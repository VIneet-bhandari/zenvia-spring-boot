package com.zenvia.rental;

import com.zenvia.rental.user.enums.Role;
import com.zenvia.rental.user.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;
import static org.hamcrest.Matchers.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@ActiveProfiles("test")
@AutoConfigureMockMvc
class RegistrationTests {
    private static final String PASSWORD = "Test passphrase 87";

    @Autowired MockMvc mvc;
    @Autowired UserRepository users;
    @Autowired PasswordEncoder encoder;

    private MockHttpServletRequestBuilder signup(String kind, String email) {
        return post("/register/" + kind).with(csrf()).param("fullName", "Test Rider")
                .param("email", email).param("password", PASSWORD).param("confirmPassword", PASSWORD);
    }

    @Test
    void formsRenderWithCsrfAndOwnerOnlyPhone() throws Exception {
        mvc.perform(get("/register/customer")).andExpect(status().isOk())
                .andExpect(content().string(containsString("_csrf")))
                .andExpect(content().string(not(containsString("phoneNumber"))));
        mvc.perform(get("/register/owner")).andExpect(status().isOk())
                .andExpect(content().string(containsString("phoneNumber")));
    }

    @Test
    void customerCannotChooseAdminAndPasswordIsHashed() throws Exception {
        mvc.perform(signup("customer", " Rider@Example.org ").param("role", "ADMIN"))
                .andExpect(redirectedUrl("/")).andExpect(flash().attribute("registered", true));
        var user = users.findByEmail("rider@example.org").orElseThrow();
        assertEquals(Role.CUSTOMER, user.getRole());
        assertTrue(encoder.matches(PASSWORD, user.getPasswordHash()));
        mvc.perform(signup("customer", "RIDER@example.org"))
                .andExpect(model().attributeHasFieldErrors("form", "email"))
                .andExpect(content().string(not(containsString(PASSWORD))));
    }

    @Test
    void ownerRequiresPhone() throws Exception {
        mvc.perform(signup("owner", "shop@example.org"))
                .andExpect(model().attributeHasFieldErrors("form", "phoneNumber"));
        mvc.perform(signup("owner", "shop@example.org").param("phoneNumber", "9876543210"))
                .andExpect(redirectedUrl("/"));
        var owner = users.findByEmail("shop@example.org").orElseThrow();
        assertEquals(Role.SHOP_OWNER, owner.getRole());
        assertEquals("9876543210", owner.getPhoneNumber());
    }

    @Test
    void invalidInputsAreRejected() throws Exception {
        mvc.perform(post("/register/customer").with(csrf()).param("email", "invalid")
                .param("password", "short").param("confirmPassword", "different"))
                .andExpect(model().attributeHasFieldErrors("form", "email", "password", "confirmPassword", "fullName"));
        mvc.perform(post("/register/customer")).andExpect(status().isForbidden());
        mvc.perform(signup("admin", "admin@example.org")).andExpect(redirectedUrl("/login"));
        assertFalse(users.existsByEmail("admin@example.org"));
    }

    @Test
    void simultaneousSubmissionsCreateOneAccount() throws Exception {
        var barrier = new CyclicBarrier(2);
        Callable<Integer> attempt = () -> {
            barrier.await(10, TimeUnit.SECONDS);
            return mvc.perform(signup("customer", "race@example.org"))
                    .andReturn().getResponse().getStatus();
        };
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(attempt);
            var second = executor.submit(attempt);
            assertEquals(java.util.Set.of(200, 302), java.util.Set.of(first.get(), second.get()));
            assertTrue(users.findByEmail("race@example.org").isPresent());
        }
    }
}
