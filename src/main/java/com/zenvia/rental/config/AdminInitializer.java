package com.zenvia.rental.config;

import com.zenvia.rental.user.entity.User;
import com.zenvia.rental.user.enums.Role;
import com.zenvia.rental.user.repository.UserRepository;
import jakarta.validation.Validator;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.nio.charset.StandardCharsets;
import java.util.Locale;

@Configuration
@Profile("bootstrap-admin")
public class AdminInitializer {
    private record Address(@NotBlank @Email @Size(max = 254) String email) {}

    @Bean
    ApplicationRunner createAdmin(UserRepository users, PasswordEncoder encoder, Validator validator) {
        return args -> {
            String email = System.getenv().getOrDefault("ADMIN_EMAIL", "").strip().toLowerCase(Locale.ROOT);
            String password = System.getenv("ADMIN_PASSWORD");
            if (!validator.validate(new Address(email)).isEmpty() || password == null ||
                    password.isBlank() || password.length() < 12 ||
                    password.getBytes(StandardCharsets.UTF_8).length > 72) {
                throw new IllegalStateException("Provide a valid ADMIN_EMAIL and ADMIN_PASSWORD.");
            }

            var existing = users.findByEmail(email);
            if (existing.isPresent()) {
                if (existing.get().getRole() != Role.ADMIN) {
                    throw new IllegalStateException("Cannot promote an existing account during startup.");
                }
                return;
            }
            users.saveAndFlush(new User("Administrator", email, encoder.encode(password), null, Role.ADMIN));
        };
    }
}
