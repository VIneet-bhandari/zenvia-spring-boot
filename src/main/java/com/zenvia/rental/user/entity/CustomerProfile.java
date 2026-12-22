package com.zenvia.rental.user.entity;

import jakarta.persistence.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;
import java.time.Instant;
import java.time.LocalDate;

@Entity
@Table(name = "customer_profiles")
public class CustomerProfile {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id")
    private User user;
    private String licenceCiphertext;
    private LocalDate licenceExpiry;
    @CreationTimestamp private Instant createdAt;
    @UpdateTimestamp private Instant updatedAt;

    protected CustomerProfile() {}

    public CustomerProfile(User user) {
        this.user = user;
    }

    public void replaceLicence(String ciphertext, LocalDate expiry) {
        licenceCiphertext = ciphertext;
        licenceExpiry = expiry;
    }

    public LocalDate getLicenceExpiry() { return licenceExpiry; }
}
