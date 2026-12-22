ALTER TABLE bookings ADD COLUMN gateway_order_id VARCHAR(64);
ALTER TABLE bookings ADD CONSTRAINT uk_booking_order UNIQUE (gateway_order_id);
ALTER TABLE bookings ADD COLUMN order_started_at TIMESTAMP(6) NULL;

CREATE TABLE payments (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    booking_id BIGINT NOT NULL,
    gateway_order_id VARCHAR(64) NOT NULL,
    gateway_payment_id VARCHAR(64) NOT NULL UNIQUE,
    amount DECIMAL(16,2) NOT NULL,
    currency VARCHAR(3) NOT NULL,
    status VARCHAR(20) NOT NULL,
    reason VARCHAR(200),
    verified_at TIMESTAMP(6) NULL,
    created_at TIMESTAMP(6) NOT NULL,
    updated_at TIMESTAMP(6) NOT NULL,
    successful_booking_id BIGINT GENERATED ALWAYS AS
        (CASE WHEN status = 'SUCCESS' THEN booking_id ELSE NULL END),
    CONSTRAINT uk_paid_once UNIQUE (successful_booking_id),
    FOREIGN KEY (booking_id) REFERENCES bookings(id),
    CHECK (status IN ('PENDING','FAILED','SUCCESS','REFUND_PENDING','REFUNDED'))
);
CREATE INDEX idx_payment_history ON payments(booking_id, created_at);
