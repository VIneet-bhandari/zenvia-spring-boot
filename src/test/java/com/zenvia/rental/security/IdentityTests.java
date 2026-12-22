package com.zenvia.rental.security;

import com.zenvia.rental.auth.service.VerificationService;
import com.zenvia.rental.user.entity.User;
import com.zenvia.rental.user.enums.Role;
import com.zenvia.rental.user.repository.UserRepository;
import com.zenvia.rental.user.service.ProfileService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.MailSender;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.security.oauth2.core.oidc.user.*;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "GOOGLE_CLIENT_ID=testing", "GOOGLE_CLIENT_SECRET=testing",
        "LICENCE_ENCRYPTION_KEY=AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=",
        "spring.mail.username=test@example.org"})
@ActiveProfiles({"test", "google"})
@AutoConfigureMockMvc
class IdentityTests {
    @Autowired MockMvc mvc;
    @Autowired GoogleUserService google;
    @Autowired UserRepository users;
    @Autowired ProfileService profiles;
    @Autowired CustomUserDetailsService local;
    @Autowired JdbcTemplate jdbc;
    @Autowired VerificationService verification;
    @MockitoBean MailSender mail;

    private OidcUser identity(String sub, String email, boolean verified) {
        var token = OidcIdToken.withTokenValue("test").subject(sub)
                .claim("email", email).claim("email_verified", verified).build();
        return new DefaultOidcUser(List.of(new org.springframework.security.core.authority.SimpleGrantedAuthority("OIDC_USER")), token);
    }

    @Test
    void googleStartsAuthorizationAndReturnsSameCustomer() throws Exception {
        mvc.perform(get("/login")).andExpect(content().string(containsString("Continue with Google")));
        mvc.perform(get("/oauth2/authorization/google")).andExpect(status().is3xxRedirection())
                .andExpect(header().string("Location", startsWith("https://accounts.google.com/")));
        var identity = identity("111", "google@example.org", true);
        google.resolve(identity);
        var principal = google.resolve(identity);
        var saved = users.findByGoogleSubject("111").orElseThrow();
        assertTrue(saved.isEmailVerified());
        assertEquals(Role.CUSTOMER, saved.getRole());
        assertThrows(UsernameNotFoundException.class, () -> local.loadUserByUsername(saved.getEmail()));
        mvc.perform(get("/dashboard").with(oidcLogin().oidcUser(principal)))
                .andExpect(redirectedUrl("/customer/dashboard"));
        mvc.perform(get("/customer/dashboard").with(oidcLogin().oidcUser(principal)))
                .andExpect(status().isOk()).andExpect(view().name("dashboard"));
        mvc.perform(get("/owner/dashboard").with(oidcLogin().oidcUser(principal)))
                .andExpect(status().isForbidden());
        mvc.perform(get("/admin/dashboard").with(oidcLogin().oidcUser(principal)))
                .andExpect(status().isForbidden());
        mvc.perform(get("/customer/profile").with(oidcLogin().oidcUser(principal)))
                .andExpect(status().isOk());
    }

    @Test
    void rejectsUnverifiedOrCollidingIdentity() {
        users.saveAndFlush(new User("Existing", "existing@example.org", "hash", null, Role.CUSTOMER));
        assertThrows(OAuth2AuthenticationException.class,
                () -> google.resolve(identity("222", "existing@example.org", true)));
        assertThrows(OAuth2AuthenticationException.class,
                () -> google.resolve(identity("333", "unknown@example.org", false)));
        assertTrue(users.findByGoogleSubject("222").isEmpty());
    }

    @Test
    void profileIsPrivateAndRequiresValidDatesAndPhone() throws Exception {
        String email = "profile@example.org";
        google.resolve(identity("444", email, true));
        var account = users.findByEmail(email).orElseThrow();
        var end = profiles.today().plusDays(5);
        assertFalse(profiles.eligibleThrough(account, end));
        var customer = user(email).roles("CUSTOMER");
        mvc.perform(get("/customer/profile").with(user("owner").roles("SHOP_OWNER")))
                .andExpect(status().isForbidden());
        mvc.perform(post("/customer/profile").with(customer).with(csrf())
                        .param("phone", "bad").param("licence", "").param("expiry", profiles.today().minusDays(1).toString()))
                .andExpect(model().attributeHasFieldErrors("form", "phone", "licence", "expiry"));
        String number = "DL012345678";
        mvc.perform(post("/customer/profile").with(customer).with(csrf()).param("userId", "-1")
                        .param("phone", "9876543210").param("licence", number).param("expiry", end.toString()))
                .andExpect(redirectedUrl("/customer/profile"));
        var updated = users.findByEmail(email).orElseThrow();
        assertTrue(profiles.eligibleThrough(updated, end));
        assertFalse(profiles.eligibleThrough(updated, end.plusDays(1)));
        String stored = jdbc.queryForObject("SELECT licence_ciphertext FROM customer_profiles WHERE user_id=?",
                String.class, account.getId());
        assertFalse(stored.contains(number));
        mvc.perform(get("/customer/profile").with(customer)).andExpect(content().string(not(containsString(number))));
    }

    @Test
    void emailedCodeIsAccountBoundAndSingleUse() throws Exception {
        String email = "mail@example.org";
        User account = users.saveAndFlush(new User("Local", email, "hash", null, Role.CUSTOMER));
        var customer = user(email).roles("CUSTOMER");
        mvc.perform(get("/verify").with(customer)).andExpect(status().isOk());
        mvc.perform(post("/verify/send").with(customer).with(csrf())).andExpect(redirectedUrl("/verify"));
        var sent = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mail).send(sent.capture());
        assertEquals(email, sent.getValue().getTo()[0]);
        String code = sent.getValue().getText().split("\n")[1];
        User other = users.saveAndFlush(new User("Other", "other@example.org", "hash", null, Role.CUSTOMER));
        assertFalse(verification.confirm(other.getId(), code));
        assertNull(verification.issue(account.getId()));
        assertFalse(verification.confirm(account.getId(), "wrong"));
        mvc.perform(post("/verify").with(customer).with(csrf()).param("code", code))
                .andExpect(redirectedUrl("/verify"));
        assertTrue(users.findByEmail(email).orElseThrow().isEmailVerified());
        assertFalse(verification.confirm(account.getId(), code));
        account.startVerification("digest", Instant.EPOCH);
        assertFalse(account.verify("digest", Instant.EPOCH.plusSeconds(900)));
    }
}
