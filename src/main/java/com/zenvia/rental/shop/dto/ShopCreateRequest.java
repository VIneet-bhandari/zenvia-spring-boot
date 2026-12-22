package com.zenvia.rental.shop.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record ShopCreateRequest(
        @NotBlank @Size(max = 100) String name,
        @NotBlank @Size(max = 1500) String description,
        @NotBlank @Size(max = 250) String address,
        @NotBlank @Size(max = 80) String city,
        @NotBlank @Size(max = 80) String state,
        @NotBlank @Pattern(regexp = "[1-9][0-9]{5}", message = "Enter a six-digit Indian PIN code.")
        String postalCode,
        @NotBlank @Pattern(regexp = "[+]?[0-9]{10,15}", message = "Enter 10 to 15 digits with an optional +.")
        String contactNumber) {
}
