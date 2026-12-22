package com.zenvia.rental.auth.service;

import com.zenvia.rental.auth.dto.RegistrationRequest;
import com.zenvia.rental.user.entity.User;
import com.zenvia.rental.user.enums.Role;
import com.zenvia.rental.user.repository.UserRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

@Service
public class RegistrationService {
    private final UserRepository users;
    private final PasswordEncoder encoder;

    public RegistrationService(UserRepository users, PasswordEncoder encoder) {
        this.users = users;
        this.encoder = encoder;
    }

    public void register(RegistrationRequest request, boolean owner) {
        if (users.existsByEmail(request.email())) {
            throw new DuplicateEmailException();
        }

        User user = new User(request.fullName(), request.email(),
                encoder.encode(request.password()),
                owner ? request.phoneNumber() : null,
                owner ? Role.SHOP_OWNER : Role.CUSTOMER);

        // The unique constraint also covers two requests passing the first check together.
        try {
            users.saveAndFlush(user);
        } catch (DataIntegrityViolationException failure) {
            if (users.existsByEmail(request.email())) {
                throw new DuplicateEmailException();
            }
            throw failure;
        }
    }
}
