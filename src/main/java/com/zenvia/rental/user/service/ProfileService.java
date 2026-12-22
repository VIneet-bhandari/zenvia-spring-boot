package com.zenvia.rental.user.service;

import com.zenvia.rental.user.dto.ProfileRequest;
import com.zenvia.rental.user.entity.CustomerProfile;
import com.zenvia.rental.user.entity.User;
import com.zenvia.rental.user.enums.Role;
import com.zenvia.rental.user.repository.*;
import jakarta.validation.Valid;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.time.LocalDate;
import java.time.Clock;
import org.springframework.beans.factory.annotation.Value;

@Service
@Validated
public class ProfileService {
    private final UserRepository users;
    private final CustomerProfileRepository profiles;
    private final LicenceProtection protection;
    private final Clock clock;
    private final boolean requireVerifiedEmail;

    public ProfileService(UserRepository users, CustomerProfileRepository profiles, LicenceProtection protection,
                          Clock clock, @Value("${zenvia.booking.require-verified-email:true}") boolean requireVerifiedEmail) {
        this.clock = clock;
        this.requireVerifiedEmail = requireVerifiedEmail;
        this.users = users;
        this.profiles = profiles;
        this.protection = protection;
    }

    public LocalDate today() { return LocalDate.now(clock); }

    public boolean needsVerification(User user) {
        return requireVerifiedEmail && !user.isEmailVerified();
    }

    public LocalDate expiry(User user) {
        return profiles.findByUserId(user.getId()).map(CustomerProfile::getLicenceExpiry).orElse(null);
    }

    public boolean eligibleThrough(User user, LocalDate end) {
        LocalDate expiry = expiry(user);
        return user.getRole() == Role.CUSTOMER && user.isEnabled() && !needsVerification(user)
                && user.getPhoneNumber() != null && !user.getPhoneNumber().isBlank()
                && expiry != null && !end.isBefore(today()) && !expiry.isBefore(end);
    }

    @Transactional
    public void save(Long accountId, @Valid ProfileRequest form) {
        if (form.expiry().isBefore(today())) throw new IllegalArgumentException("Expired licence");
        User user = users.findLockedById(accountId).orElseThrow();
        user.updateCustomerPhone(form.phone());
        var profile = profiles.findByUserId(accountId).orElseGet(() -> new CustomerProfile(user));
        profile.replaceLicence(protection.encrypt(accountId, form.licence()), form.expiry());
        profiles.save(profile);
    }
}
