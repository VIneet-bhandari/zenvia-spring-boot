CREATE TABLE email_notifications (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    booking_id BIGINT NOT NULL UNIQUE,
    status VARCHAR(16) NOT NULL,
    attempt_count INT NOT NULL DEFAULT 0,
    next_attempt_at TIMESTAMP(6) NULL,
    sent_at TIMESTAMP(6) NULL,
    last_error VARCHAR(160),
    created_at TIMESTAMP(6) NOT NULL,
    FOREIGN KEY (booking_id) REFERENCES bookings(id),
    CHECK (status IN ('PENDING', 'PROCESSING', 'SENT', 'FAILED'))
);
CREATE INDEX idx_email_due ON email_notifications(status, next_attempt_at);
CREATE INDEX idx_rental_completion ON bookings(status, end_date);
