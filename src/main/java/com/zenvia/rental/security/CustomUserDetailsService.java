package com.zenvia.rental.security;

import com.zenvia.rental.user.repository.UserRepository;
import org.springframework.security.core.userdetails.*;
import org.springframework.stereotype.Service;

import java.util.Locale;

@Service
public class CustomUserDetailsService implements UserDetailsService {
    private final UserRepository users;

    public CustomUserDetailsService(UserRepository users) {
        this.users = users;
    }

    @Override
    public UserDetails loadUserByUsername(String email) {
        var account = users.findByEmail(email.strip().toLowerCase(Locale.ROOT))
                .filter(user -> user.getPasswordHash() != null)
                .orElseThrow(() -> new UsernameNotFoundException("Unknown account"));

        return User.withUsername(account.getEmail())
                .password(account.getPasswordHash())
                .roles(account.getRole().name())
                .disabled(!account.isEnabled())
                .build();
    }
}
