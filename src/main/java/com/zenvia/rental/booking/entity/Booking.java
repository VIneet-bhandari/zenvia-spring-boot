package com.zenvia.rental.booking.entity;

import com.zenvia.rental.booking.enums.BookingStatus;
import com.zenvia.rental.booking.dto.RentalQuote;
import java.util.UUID;
import com.zenvia.rental.user.entity.User;
import com.zenvia.rental.vehicle.entity.Vehicle;
import jakarta.persistence.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.type.SqlTypes;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

@Entity
@Table(name = "bookings")
public class Booking {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String bookingReference;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private User customer;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private Vehicle vehicle;

    private LocalDate startDate;
    private LocalDate endDate;
    private int totalDays;
    @Column(precision = 12, scale = 2)
    private BigDecimal dailyPrice;
    @Column(precision = 14, scale = 2)
    private BigDecimal totalAmount;
    private String currency;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    private BookingStatus status;
    private Instant expiresAt;
    private Instant confirmedAt;
    private String gatewayOrderId;
    private Instant orderStartedAt;
    @CreationTimestamp private Instant createdAt;
    @UpdateTimestamp private Instant updatedAt;

    protected Booking() {}

    public Booking(User customer, Vehicle vehicle, RentalQuote quote, Instant expiresAt) {
        this.customer = customer;
        this.vehicle = vehicle;
        this.bookingReference = UUID.randomUUID().toString();
        this.startDate = quote.startDate();
        this.endDate = quote.endDate();
        this.totalDays = quote.totalDays();
        this.dailyPrice = quote.dailyPrice();
        this.totalAmount = quote.totalAmount();
        this.currency = quote.currency();
        this.status = BookingStatus.PENDING_PAYMENT;
        this.expiresAt = expiresAt;
    }

    public String getBookingReference() { return bookingReference; }
    public String getGatewayOrderId() { return gatewayOrderId; }
    public Instant getOrderStartedAt() { return orderStartedAt; }
    public void startOrder(Instant now) { orderStartedAt = now; }
    public void attachOrder(String orderId) { gatewayOrderId = orderId; }

    public void confirm(Instant now) {
        if (statusAt(now) != BookingStatus.PENDING_PAYMENT) throw new IllegalStateException("Inactive hold");
        status = BookingStatus.CONFIRMED;
        confirmedAt = now;
    }
    public Vehicle getVehicle() { return vehicle; }
    public Instant getExpiresAt() { return expiresAt; }
    public BookingStatus statusAt(Instant now) {
        if (status == BookingStatus.PENDING_PAYMENT && !expiresAt.isAfter(now)) return BookingStatus.EXPIRED;
        return status;
    }

    public RentalQuote quote() {
        return new RentalQuote(startDate, endDate, totalDays, dailyPrice, totalAmount, currency);
    }
}
