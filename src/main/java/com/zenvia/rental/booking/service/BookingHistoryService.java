package com.zenvia.rental.booking.service;

import com.zenvia.rental.booking.dto.BookingSummary;
import com.zenvia.rental.booking.repository.BookingRepository;
import com.zenvia.rental.user.entity.User;
import com.zenvia.rental.user.enums.Role;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import java.util.List;

@Service
public class BookingHistoryService {
    private final BookingRepository bookings;

    public BookingHistoryService(BookingRepository bookings) {
        this.bookings = bookings;
    }

    public List<BookingSummary> forOwner(User owner) {
        if (!owner.isEnabled() || owner.getRole() != Role.SHOP_OWNER || owner.getId() == null) {
            throw new AccessDeniedException("Shop owner required");
        }
        return bookings.overview(owner.getId());
    }

    public List<BookingSummary> forAdmin(User admin) {
        if (!admin.isEnabled() || admin.getRole() != Role.ADMIN) {
            throw new AccessDeniedException("Administrator required");
        }
        return bookings.overview(null);
    }
}
