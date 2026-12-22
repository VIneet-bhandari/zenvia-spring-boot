ALTER TABLE users MODIFY COLUMN password_hash VARCHAR(100) NULL;
ALTER TABLE users ADD COLUMN google_subject VARCHAR(255);
ALTER TABLE users ADD CONSTRAINT uk_google_subject UNIQUE (google_subject);
ALTER TABLE users ADD CONSTRAINT chk_identity CHECK (password_hash IS NOT NULL OR google_subject IS NOT NULL);
ALTER TABLE users ADD COLUMN verification_digest VARCHAR(64);
ALTER TABLE users ADD COLUMN verification_expires TIMESTAMP(6) NULL;

CREATE TABLE customer_profiles (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL UNIQUE,
    licence_ciphertext VARCHAR(256) NOT NULL,
    licence_expiry DATE NOT NULL,
    created_at TIMESTAMP(6) NOT NULL,
    updated_at TIMESTAMP(6) NOT NULL,
    FOREIGN KEY (user_id) REFERENCES users(id)
);
