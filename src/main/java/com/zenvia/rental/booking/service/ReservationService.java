package com.zenvia.rental.booking.service;

import com.zenvia.rental.booking.dto.ReservationView;
import com.zenvia.rental.booking.entity.Booking;
import com.zenvia.rental.booking.repository.BookingRepository;
import com.zenvia.rental.shop.enums.ShopApprovalStatus;
import com.zenvia.rental.shop.repository.ShopRepository;
import com.zenvia.rental.user.enums.Role;
import com.zenvia.rental.user.repository.UserRepository;
import com.zenvia.rental.user.service.ProfileService;
import com.zenvia.rental.vehicle.repository.VehicleRepository;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;

@Service
public class ReservationService {
    private static final Duration HOLD = Duration.ofMinutes(10);
    private final UserRepository users;
    private final ShopRepository shops;
    private final VehicleRepository vehicles;
    private final BookingRepository bookings;
    private final AvailabilityService availability;
    private final ProfileService profiles;
    private final Clock clock;

    public ReservationService(UserRepository users, ShopRepository shops, VehicleRepository vehicles,
                              BookingRepository bookings, AvailabilityService availability,
                              ProfileService profiles, Clock clock) {
        this.users = users;
        this.shops = shops;
        this.vehicles = vehicles;
        this.bookings = bookings;
        this.availability = availability;
        this.profiles = profiles;
        this.clock = clock;
    }

    private ResponseStatusException unavailable() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Vehicle unavailable.");
    }

    // READ_COMMITTED makes the overlap query see the previous lock holder's committed reservation.
    @Transactional(isolation = Isolation.READ_COMMITTED, timeout = 10)
    public String reserve(Long customerId, Long vehicleId, LocalDate start, LocalDate end) {
        var customer = users.findLockedById(customerId)
                .filter(user -> user.isEnabled() && user.getRole() == Role.CUSTOMER)
                .orElseThrow(() -> new AccessDeniedException("Customer account required"));

        // A shared shop lock blocks deletion but lets other vehicles be reserved independently.
        Long shopId = vehicles.shopIdFor(vehicleId).orElseThrow(this::unavailable);
        shops.findSharedByIdAndApprovalStatusAndDeletedAtIsNull(shopId, ShopApprovalStatus.APPROVED)
                .orElseThrow(this::unavailable);
        var vehicle = vehicles.findLockedByIdAndShop_IdAndDeletedAtIsNull(vehicleId, shopId)
                .orElseThrow(this::unavailable);

        var now = clock.instant();
        var quote = availability.calculate(vehicleId, vehicle.getDailyPrice(), start, end, now);
        if (profiles.needsVerification(customer)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Verify your email before reserving.");
        }
        if (!profiles.eligibleThrough(customer, end)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Add your phone number and a driving licence valid through the return date.");
        }
        var booking = new Booking(customer, vehicle, quote, now.plus(HOLD));
        return bookings.saveAndFlush(booking).getBookingReference();
    }

    public ReservationView details(Long customerId, String reference) {
        var booking = bookings.findByBookingReferenceAndCustomer_Id(reference, customerId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Reservation unavailable."));
        return ReservationView.from(booking, clock.instant());
    }

    public List<ReservationView> mine(Long customerId) {
        var now = clock.instant();
        return bookings.findByCustomer_IdOrderByCreatedAtDesc(customerId).stream()
                .map(booking -> ReservationView.from(booking, now)).toList();
    }
}
