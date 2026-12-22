package com.zenvia.rental.notification.entity;

import com.zenvia.rental.booking.entity.Booking;
import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import java.time.Instant;

@Entity
@Table(name = "email_notifications")
public class EmailNotification {
    private static final int MAX_ATTEMPTS = 5;
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @OneToOne(fetch = FetchType.LAZY, optional = false)
    private Booking booking;
    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    private EmailStatus status = EmailStatus.PENDING;
    private int attemptCount;
    private Instant nextAttemptAt;
    private Instant sentAt;
    private String lastError;
    private Instant createdAt;

    protected EmailNotification() {}

    public EmailNotification(Booking booking, Instant now) {
        this.booking = booking;
        createdAt = now;
        nextAttemptAt = now;
    }

    public int claim(Instant now) {
        if (nextAttemptAt == null || nextAttemptAt.isAfter(now)) return 0;
        if (attemptCount >= MAX_ATTEMPTS) {
            status = EmailStatus.FAILED;
            lastError = "Delivery did not finish";
            nextAttemptAt = null;
            return 0;
        }
        status = EmailStatus.PROCESSING;
        // A worker interrupted by a restart can be replaced after five minutes.
        nextAttemptAt = now.plusSeconds(300);
        return ++attemptCount;
    }

    public void finish(int attempt, Instant now, boolean delivered) {
        if (status != EmailStatus.PROCESSING || attempt != attemptCount) return;
        nextAttemptAt = null;
        if (delivered) {
            status = EmailStatus.SENT;
            sentAt = now;
            lastError = null;
        } else {
            lastError = "Confirmation delivery failed";
            status = attemptCount >= MAX_ATTEMPTS ? EmailStatus.FAILED : EmailStatus.PENDING;
            if (status == EmailStatus.PENDING) nextAttemptAt = now.plusSeconds(60L << (attemptCount - 1));
        }
    }
}
