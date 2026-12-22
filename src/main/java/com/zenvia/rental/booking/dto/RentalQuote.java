package com.zenvia.rental.booking.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

public record RentalQuote(LocalDate startDate, LocalDate endDate, int totalDays,
                          BigDecimal dailyPrice, BigDecimal totalAmount, String currency) {}
