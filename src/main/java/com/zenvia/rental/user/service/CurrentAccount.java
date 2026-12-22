package com.zenvia.rental.user.service;

import com.zenvia.rental.user.entity.User;
import com.zenvia.rental.user.repository.UserRepository;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.stereotype.Service;

@Service
public class CurrentAccount {
    private final UserRepository users;

    public CurrentAccount(UserRepository users) {
        this.users = users;
    }

    public User get(Authentication authentication) {
        var result = authentication.getPrincipal() instanceof OidcUser google
                ? users.findByGoogleSubject(google.getSubject())
                : users.findByEmail(authentication.getName());
        return result.filter(User::isEnabled).orElseThrow(() -> new AccessDeniedException("Account unavailable"));
    }
}
