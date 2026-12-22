package com.zenvia.rental.auth.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.Locale;

public record RegistrationRequest(
        @NotBlank @Size(max = 100) String fullName,
        @NotBlank @Email @Size(max = 254) String email,
        String phoneNumber,
        @NotBlank @Size(min = 12, max = 72) String password,
        @NotBlank String confirmPassword) {

    public RegistrationRequest {
        if (fullName != null) fullName = fullName.strip();
        if (email != null) email = email.strip().toLowerCase(Locale.ROOT);
        if (phoneNumber != null) phoneNumber = phoneNumber.strip();
    }

    @Override
    public String toString() {
        return "RegistrationRequest[redacted]";
    }
}
