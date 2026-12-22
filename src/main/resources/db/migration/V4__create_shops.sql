CREATE TABLE shops (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    owner_id BIGINT NOT NULL,
    name VARCHAR(100) NOT NULL,
    description VARCHAR(1500) NOT NULL,
    address VARCHAR(250) NOT NULL,
    city VARCHAR(80) NOT NULL,
    state VARCHAR(80) NOT NULL,
    postal_code VARCHAR(6) NOT NULL,
    contact_number VARCHAR(16) NOT NULL,
    approval_status VARCHAR(20) NOT NULL DEFAULT 'PENDING_APPROVAL',
    created_at TIMESTAMP(6) NOT NULL,
    updated_at TIMESTAMP(6) NOT NULL,
    deleted_at TIMESTAMP(6) NULL,
    -- A deleted shop contributes NULL, so its owner can create a replacement.
    active_owner_id BIGINT GENERATED ALWAYS AS
        (CASE WHEN deleted_at IS NULL THEN owner_id ELSE NULL END),
    CONSTRAINT uk_active_shop UNIQUE (active_owner_id),
    CONSTRAINT fk_shop_owner FOREIGN KEY (owner_id) REFERENCES users(id),
    CONSTRAINT chk_shop_status CHECK (approval_status IN ('PENDING_APPROVAL', 'APPROVED', 'REJECTED'))
);
CREATE INDEX idx_shop_listing ON shops (approval_status, deleted_at);
