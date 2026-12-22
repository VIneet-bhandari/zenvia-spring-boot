package com.zenvia.rental.notification.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

public record Confirmation(String email, String customer, String reference, String shop, String address,
                           String city, String state, String postalCode, String phone, String vehicle,
                           String registration, LocalDate start, LocalDate end, int days,
                           BigDecimal dailyPrice, BigDecimal total, String currency, String paymentId) {}
