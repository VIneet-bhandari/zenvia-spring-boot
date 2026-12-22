package com.zenvia.rental;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.stereotype.Controller;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;

@SpringBootTest
@ActiveProfiles("test")
@AutoConfigureMockMvc
@Import(ZenviaApplicationTests.FailingController.class)
class ZenviaApplicationTests {

    @Autowired
    private MockMvc mvc;

    @Test
    void homeRendersWithoutLogin() throws Exception {
        mvc.perform(get("/"))
                .andExpect(status().isOk())
                .andExpect(view().name("home"))
                .andExpect(model().attribute("brand", "Zenvia"))
                .andExpect(content().string(containsString("Your ride.")))
                .andExpect(content().string(containsString("List your shop")))
                .andExpect(content().string(not(containsString("My dashboard"))));
    }

    @Test
    void signedInCustomerSeesDashboardInsteadOfRegistration() throws Exception {
        mvc.perform(get("/").with(user("customer@example.org").roles("CUSTOMER")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("My dashboard")))
                .andExpect(content().string(not(containsString("List your shop"))));
    }

    @ParameterizedTest
    @ValueSource(strings = {"/css/site.css", "/css/bootstrap-grid.min.css", "/css/manrope.woff2",
            "/images/mark.svg", "/images/ghats.jpg", "/js/site.js", "/js/checkout.js", "/js/calendar.js"})
    void browserAssetsArePublic(String path) throws Exception {
        mvc.perform(get(path)).andExpect(status().isOk());
    }

    @ParameterizedTest
    @ValueSource(strings = {"/admin/payments", "/owner/dashboard"})
    void customerCannotOpenStaffPages(String path) throws Exception {
        mvc.perform(get(path).with(user("customer@example.org").roles("CUSTOMER")))
                .andExpect(status().isForbidden());
    }

    @Test
    void loginFormIncludesCsrfToken() throws Exception {
        mvc.perform(get("/login")).andExpect(status().isOk())
                .andExpect(content().string(containsString("_csrf")));
    }

    @Test
    void unexpectedErrorsHideDetails() throws Exception {
        mvc.perform(get("/css/test-error"))
                .andExpect(status().isInternalServerError())
                .andExpect(view().name("error/500"))
                .andExpect(content().string(not(containsString("internal detail"))));
    }

    @Controller
    static class FailingController {
        @GetMapping("/css/test-error")
        String fail() {
            throw new IllegalStateException("internal detail");
        }
    }
}
