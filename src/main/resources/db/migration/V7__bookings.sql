CREATE TABLE bookings (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    booking_reference VARCHAR(40) NOT NULL UNIQUE,
    customer_id BIGINT NOT NULL,
    vehicle_id BIGINT NOT NULL,
    start_date DATE NOT NULL,
    end_date DATE NOT NULL,
    total_days INT NOT NULL,
    daily_price DECIMAL(12,2) NOT NULL,
    total_amount DECIMAL(14,2) NOT NULL,
    currency VARCHAR(3) NOT NULL,
    status VARCHAR(20) NOT NULL,
    expires_at TIMESTAMP(6) NULL,
    confirmed_at TIMESTAMP(6) NULL,
    created_at TIMESTAMP(6) NOT NULL,
    updated_at TIMESTAMP(6) NOT NULL,
    FOREIGN KEY (customer_id) REFERENCES users(id),
    FOREIGN KEY (vehicle_id) REFERENCES vehicles(id),
    CHECK (total_days BETWEEN 1 AND 14 AND total_days = TIMESTAMPDIFF(DAY, start_date, end_date) + 1),
    CHECK (daily_price > 0 AND total_amount = daily_price * total_days),
    CHECK (status IN ('PENDING_PAYMENT', 'CONFIRMED', 'EXPIRED', 'CANCELLED', 'COMPLETED')),
    CHECK (status <> 'PENDING_PAYMENT' OR expires_at IS NOT NULL)
);
CREATE INDEX idx_booking_dates ON bookings(vehicle_id, status, start_date, end_date);
CREATE INDEX idx_booking_expiry ON bookings(status, expires_at);
