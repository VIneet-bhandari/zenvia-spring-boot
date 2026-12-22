package com.zenvia.rental.user.dto;

import jakarta.validation.constraints.*;
import org.springframework.format.annotation.DateTimeFormat;
import java.time.LocalDate;

public record ProfileRequest(
        @NotBlank @Pattern(regexp = "[+]?[0-9]{10,15}", message = "Enter 10 to 15 digits with an optional +.")
        String phone,
        @NotBlank @Pattern(regexp = "(?=.*[0-9])[A-Za-z0-9][A-Za-z0-9 /-]{5,29}",
                message = "Enter 6 to 30 characters, including at least one digit.")
        String licence,
        @NotNull @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
        LocalDate expiry) {
    @Override public String toString() { return "ProfileRequest[redacted]"; }
}
