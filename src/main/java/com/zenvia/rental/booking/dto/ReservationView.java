package com.zenvia.rental.booking.dto;

import com.zenvia.rental.booking.entity.Booking;
import com.zenvia.rental.booking.enums.BookingStatus;
import java.time.Instant;

public record ReservationView(String reference, String shopName, String vehicleName, Long vehicleId, RentalQuote quote,
                              BookingStatus status, Instant expiresAt, Instant serverTime, boolean hasOrder) {
    public static ReservationView from(Booking booking, Instant now) {
        var vehicle = booking.getVehicle();
        return new ReservationView(booking.getBookingReference(), vehicle.getShopName(), vehicle.getName(), vehicle.getId(),
                booking.quote(), booking.statusAt(now), booking.getExpiresAt(), now, booking.getGatewayOrderId() != null);
    }
}
