package com.zenvia.rental.booking.service;

import com.zenvia.rental.booking.dto.Availability;
import com.zenvia.rental.booking.dto.RentalQuote;
import com.zenvia.rental.booking.repository.BookingRepository;
import com.zenvia.rental.vehicle.service.VehicleService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import java.math.BigDecimal;
import java.time.*;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.TreeSet;

@Service
public class AvailabilityService {
    private static final int MAX_DAYS = 14;
    private final BookingRepository bookings;
    private final VehicleService vehicles;
    private final Clock clock;

    public AvailabilityService(BookingRepository bookings, VehicleService vehicles, Clock clock) {
        this.bookings = bookings;
        this.vehicles = vehicles;
        this.clock = clock;
    }

    public Availability calendar(Long vehicleId) {
        return calendar(vehicleId, clock.instant());
    }

    private Availability calendar(Long vehicleId, Instant now) {
        var today = LocalDate.ofInstant(now, clock.getZone());
        var lastDate = YearMonth.from(today).plusMonths(1).atEndOfMonth();
        var blocked = new TreeSet<LocalDate>();
        for (var range : bookings.blockingRanges(vehicleId, today, lastDate, now)) {
            LocalDate first = range.startDate().isBefore(today) ? today : range.startDate();
            LocalDate last = range.endDate().isAfter(lastDate) ? lastDate : range.endDate();
            first.datesUntil(last.plusDays(1)).forEach(blocked::add);
        }
        return new Availability(today, lastDate, MAX_DAYS, List.copyOf(blocked));
    }

    public RentalQuote quote(Long vehicleId, LocalDate start, LocalDate end) {
        var vehicle = vehicles.listing(vehicleId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Vehicle unavailable."));
        return calculate(vehicleId, vehicle.dailyPrice(), start, end, clock.instant());
    }

    RentalQuote calculate(Long vehicleId, BigDecimal dailyPrice, LocalDate start, LocalDate end, Instant now) {
        var window = calendar(vehicleId, now);
        if (start == null || end == null || end.isBefore(start)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Select a valid start and end date.");
        }
        if (start.isBefore(window.today()) || end.isAfter(window.lastDate())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose dates within the displayed rental window.");
        }
        long days = ChronoUnit.DAYS.between(start, end) + 1;
        if (days > MAX_DAYS) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose at most 14 days including both dates.");
        }
        if (window.unavailable().stream().anyMatch(day -> !day.isBefore(start) && !day.isAfter(end))) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Your selection includes an unavailable date.");
        }
        var total = dailyPrice.multiply(BigDecimal.valueOf(days));
        return new RentalQuote(start, end, (int) days, dailyPrice, total, "INR");
    }
}
