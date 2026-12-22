package com.zenvia.rental.vehicle.dto;

import com.zenvia.rental.vehicle.enums.VehicleType;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.util.Locale;

public record VehicleRequest(
        @NotBlank @Size(max = 100) String name,
        @NotNull VehicleType type,
        @NotBlank @Pattern(regexp = "(?=.*[A-Z])(?=.*[0-9])[A-Z0-9]{6,16}",
                message = "Use 6 to 16 letters and digits.") String registrationNumber,
        @NotNull @Positive Integer engineCapacityCc,
        @NotBlank @Size(max = 250) String engineDetails,
        @NotBlank @Size(max = 1500) String description,
        @NotNull @Positive @Digits(integer = 10, fraction = 2) BigDecimal dailyPrice) {

    public VehicleRequest {
        if (registrationNumber != null) {
            registrationNumber = registrationNumber.replaceAll("[ -]", "").toUpperCase(Locale.ROOT);
        }
    }
}
