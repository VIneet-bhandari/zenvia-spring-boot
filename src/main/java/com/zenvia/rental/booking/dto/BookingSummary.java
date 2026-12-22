package com.zenvia.rental.booking.dto;

import com.zenvia.rental.booking.enums.BookingStatus;
import com.zenvia.rental.notification.entity.EmailStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

public record BookingSummary(String reference, String shop, String vehicle, String registration,
                             String customer, LocalDate start, LocalDate end, BigDecimal total,
                             String currency, BookingStatus status, Instant expiresAt, EmailStatus emailStatus) {
    public BookingStatus statusAt(Instant now) {
        return status == BookingStatus.PENDING_PAYMENT && !expiresAt.isAfter(now) ? BookingStatus.EXPIRED : status;
    }
}
