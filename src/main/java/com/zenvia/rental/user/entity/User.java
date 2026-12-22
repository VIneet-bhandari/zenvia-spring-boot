package com.zenvia.rental.user.entity;

import com.zenvia.rental.user.enums.Role;
import jakarta.persistence.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;

@Entity
@Table(name = "users")
public class User {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String fullName;
    private String email;
    private String passwordHash;
    private String phoneNumber;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "account_role")
    private Role role;

    private boolean emailVerified;
    private String googleSubject;
    private String verificationDigest;
    private Instant verificationExpires;
    private boolean enabled = true;

    @CreationTimestamp
    private Instant createdAt;

    @UpdateTimestamp
    private Instant updatedAt;

    protected User() {
        // JPA uses this constructor when loading a row.
    }

    public User(String fullName, String email, String passwordHash, String phoneNumber, Role role) {
        this.fullName = fullName;
        this.email = email;
        this.passwordHash = passwordHash;
        this.phoneNumber = phoneNumber;
        this.role = role;
    }

    public String getEmail() { return email; }
    public Long getId() { return id; }
    public String getGoogleSubject() { return googleSubject; }
    public boolean isEmailVerified() { return emailVerified; }

    public static User googleCustomer(String name, String email, String subject) {
        User user = new User(name, email, null, null, Role.CUSTOMER);
        user.googleSubject = subject;
        user.emailVerified = true;
        return user;
    }

    public void updateCustomerPhone(String phone) {
        if (role != Role.CUSTOMER) throw new IllegalStateException();
        phoneNumber = phone;
    }

    public boolean canSendVerification(Instant now) {
        if (emailVerified) return false;
        if (verificationExpires == null) return true;
        Instant lastSent = verificationExpires.minusSeconds(15 * 60);
        return !now.isBefore(lastSent.plusSeconds(60));
    }

    public void startVerification(String digest, Instant now) {
        verificationDigest = digest;
        verificationExpires = now.plusSeconds(15 * 60);
    }

    public boolean verify(String digest, Instant now) {
        if (verificationExpires == null || !now.isBefore(verificationExpires)
                || !digest.equals(verificationDigest)) return false;
        emailVerified = true;
        verificationExpires = null;
        verificationDigest = null;
        return true;
    }
    public boolean isEnabled() { return enabled; }
    public String getPasswordHash() { return passwordHash; }
    public Role getRole() { return role; }
    public String getPhoneNumber() { return phoneNumber; }
}
