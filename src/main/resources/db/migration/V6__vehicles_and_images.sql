CREATE TABLE vehicles (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    shop_id BIGINT NOT NULL,
    name VARCHAR(100) NOT NULL,
    vehicle_type VARCHAR(10) NOT NULL,
    registration_number VARCHAR(16) NOT NULL,
    engine_capacity_cc INT NOT NULL,
    engine_details VARCHAR(250) NOT NULL,
    description VARCHAR(1500) NOT NULL,
    daily_price DECIMAL(12,2) NOT NULL,
    created_at TIMESTAMP(6) NOT NULL,
    updated_at TIMESTAMP(6) NOT NULL,
    deleted_at TIMESTAMP(6) NULL,
    active_registration VARCHAR(16) GENERATED ALWAYS AS
        (CASE WHEN deleted_at IS NULL THEN registration_number ELSE NULL END),
    CONSTRAINT uk_active_registration UNIQUE (active_registration),
    FOREIGN KEY (shop_id) REFERENCES shops(id),
    CHECK (vehicle_type IN ('BIKE', 'SCOOTY')),
    CHECK (engine_capacity_cc > 0),
    CHECK (daily_price > 0)
);
CREATE INDEX idx_vehicle_shop ON vehicles(shop_id, deleted_at);

CREATE TABLE shop_images (
    shop_id BIGINT NOT NULL,
    display_order INT NOT NULL,
    image_url VARCHAR(255) NOT NULL UNIQUE,
    PRIMARY KEY (shop_id, display_order),
    FOREIGN KEY (shop_id) REFERENCES shops(id),
    CHECK (display_order BETWEEN 0 AND 4)
);

CREATE TABLE vehicle_images (
    vehicle_id BIGINT NOT NULL,
    display_order INT NOT NULL,
    image_url VARCHAR(255) NOT NULL UNIQUE,
    PRIMARY KEY (vehicle_id, display_order),
    FOREIGN KEY (vehicle_id) REFERENCES vehicles(id),
    CHECK (display_order BETWEEN 0 AND 4)
);
