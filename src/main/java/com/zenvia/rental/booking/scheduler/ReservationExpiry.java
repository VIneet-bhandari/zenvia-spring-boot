package com.zenvia.rental.booking.scheduler;

import com.zenvia.rental.booking.repository.BookingRepository;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import java.time.Clock;
import java.time.LocalDate;

@Component
public class ReservationExpiry {
    private final BookingRepository bookings;
    private final Clock clock;

    public ReservationExpiry(BookingRepository bookings, Clock clock) {
        this.bookings = bookings;
        this.clock = clock;
    }

    @Scheduled(initialDelay = 30000, fixedDelay = 30000)
    @Transactional
    public void expire() {
        bookings.expireDue(clock.instant());
    }

    @Scheduled(initialDelay = 0, fixedDelay = 60000)
    @Transactional
    public void completeRentals() {
        bookings.completePastRentals(LocalDate.now(clock), clock.instant());
    }
}
