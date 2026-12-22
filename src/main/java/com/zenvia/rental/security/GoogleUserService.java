package com.zenvia.rental.security;

import com.zenvia.rental.user.entity.User;
import com.zenvia.rental.user.enums.Role;
import com.zenvia.rental.user.repository.UserRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.client.oidc.userinfo.OidcUserRequest;
import org.springframework.security.oauth2.client.oidc.userinfo.OidcUserService;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Locale;

@Service
public class GoogleUserService extends OidcUserService {
    private final UserRepository users;

    public GoogleUserService(UserRepository users) {
        this.users = users;
    }

    @Override
    public OidcUser loadUser(OidcUserRequest request) {
        if (!"google".equals(request.getClientRegistration().getRegistrationId())) {
            throw new OAuth2AuthenticationException("unsupported_provider");
        }
        return resolve(super.loadUser(request));
    }

    OidcUser resolve(OidcUser identity) {
        if (!Boolean.TRUE.equals(identity.getEmailVerified()) || identity.getEmail() == null ||
                identity.getEmail().isBlank() || identity.getEmail().length() > 254 ||
                identity.getSubject() == null || identity.getSubject().isBlank()) {
            throw new OAuth2AuthenticationException("invalid_identity");
        }
        String email = identity.getEmail().strip().toLowerCase(Locale.ROOT);
        String subject = identity.getSubject();
        var existing = users.findByGoogleSubject(subject);
        if (existing.isPresent()) {
            User account = existing.get();
            if (!account.isEnabled() || account.getRole() != Role.CUSTOMER ||
                    !email.equals(account.getEmail()) || !subject.equals(account.getGoogleSubject())) {
                throw new OAuth2AuthenticationException("account_unavailable");
            }
        } else {
            // Matching an email alone must never grant access to an existing account.
            if (users.existsByEmail(email)) throw new OAuth2AuthenticationException("email_in_use");
            String name = identity.getFullName();
            if (name == null || name.isBlank() || name.length() > 100) name = "Customer";
            try {
                users.saveAndFlush(User.googleCustomer(name, email, subject));
            } catch (DataIntegrityViolationException conflict) {
                throw new OAuth2AuthenticationException("identity_conflict");
            }
        }
        return new DefaultOidcUser(List.of(new SimpleGrantedAuthority("ROLE_CUSTOMER")),
                identity.getIdToken(), identity.getUserInfo());
    }
}
