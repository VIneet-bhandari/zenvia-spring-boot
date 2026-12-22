package com.zenvia.rental.payment.service;

import com.zenvia.rental.booking.entity.Booking;
import com.zenvia.rental.booking.enums.BookingStatus;
import com.zenvia.rental.booking.repository.BookingRepository;
import com.zenvia.rental.payment.dto.GatewayPayment;
import com.zenvia.rental.payment.entity.Payment;
import com.zenvia.rental.payment.enums.PaymentStatus;
import com.zenvia.rental.payment.repository.PaymentRepository;
import com.zenvia.rental.notification.entity.EmailNotification;
import com.zenvia.rental.notification.repository.NotificationRepository;
import com.zenvia.rental.shop.enums.ShopApprovalStatus;
import com.zenvia.rental.shop.repository.ShopRepository;
import com.zenvia.rental.vehicle.repository.VehicleRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import java.time.Clock;
import java.time.LocalDate;

@Service
public class PaymentTransactions {
    public record OrderPlan(String reference, long amount, String orderId, boolean create) {}

    private final BookingRepository bookings;
    private final PaymentRepository payments;
    private final NotificationRepository notifications;
    private final ShopRepository shops;
    private final VehicleRepository vehicles;
    private final Clock clock;

    public PaymentTransactions(BookingRepository bookings, PaymentRepository payments,
                               ShopRepository shops, VehicleRepository vehicles, Clock clock,
                               NotificationRepository notifications) {
        this.notifications = notifications;
        this.bookings = bookings;
        this.payments = payments;
        this.shops = shops;
        this.vehicles = vehicles;
        this.clock = clock;
    }

    private Booking ownedHold(String reference, Long customer) {
        var booking = bookings.findLockedByBookingReferenceAndCustomer_Id(reference, customer)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        if (booking.statusAt(clock.instant()) != BookingStatus.PENDING_PAYMENT ||
                booking.quote().startDate().isBefore(LocalDate.now(clock))) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "This reservation is no longer payable.");
        }
        return booking;
    }

    @Transactional
    public OrderPlan prepare(String reference, Long customer) {
        var booking = ownedHold(reference, customer);
        long amount = booking.quote().totalAmount().movePointRight(2).longValueExact();
        if (!"INR".equals(booking.quote().currency()) || amount < 100) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Test checkout requires at least INR 1.");
        }
        boolean create = booking.getGatewayOrderId() == null && booking.getOrderStartedAt() == null;
        if (create) booking.startOrder(clock.instant());
        return new OrderPlan(booking.getBookingReference(), amount, booking.getGatewayOrderId(), create);
    }

    @Transactional
    public boolean retryAfterLookup(String reference, Long customer) {
        var booking = ownedHold(reference, customer);
        var now = clock.instant();
        if (booking.getGatewayOrderId() != null ||
                booking.getOrderStartedAt().plusSeconds(30).isAfter(now)) return false;
        booking.startOrder(now);
        return true;
    }

    @Transactional
    public void attach(String reference, Long customer, String orderId) {
        var booking = ownedHold(reference, customer);
        if (booking.getGatewayOrderId() != null && !booking.getGatewayOrderId().equals(orderId)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Order already assigned.");
        }
        booking.attachOrder(orderId);
    }

    // Only authenticated gateway responses reach this transaction. Lock in reservation order.
    @Transactional(isolation = Isolation.READ_COMMITTED, timeout = 10)
    public void settle(GatewayPayment result) {
        String orderId = result.orderId();
        if (orderId == null || !orderId.matches("order_[A-Za-z0-9]{1,58}") ||
                result.id() == null || !result.id().matches("pay_[A-Za-z0-9]{1,60}") ||
                result.currency() == null || !result.currency().matches("[A-Z]{3}") || result.amount() <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid payment details.");
        }
        var vehicleId = bookings.vehicleForOrder(orderId).orElse(null);
        if (vehicleId == null) return; // Unrelated order on the same merchant account.
        var shopId = vehicles.shopIdFor(vehicleId).orElseThrow();
        var shop = shops.findSharedByIdAndApprovalStatusAndDeletedAtIsNull(shopId, ShopApprovalStatus.APPROVED);
        var vehicle = vehicles.findLockedById(vehicleId).orElseThrow();
        var booking = bookings.findLockedByGatewayOrderId(orderId).orElseThrow();
        if (!orderId.equals(booking.getGatewayOrderId())) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        var attempt = payments.findByGatewayPaymentId(result.id()).orElseGet(() -> new Payment(booking, result));
        if (!orderId.equals(attempt.getGatewayOrderId())) throw new ResponseStatusException(HttpStatus.CONFLICT);
        if (attempt.getStatus() == PaymentStatus.SUCCESS || attempt.getStatus() == PaymentStatus.REFUNDED) return;
        var now = clock.instant();
        var quote = booking.quote();
        if ("refunded".equals(result.status()) && result.refunded() != null && result.refunded() == result.amount()) {
            attempt.record(PaymentStatus.REFUNDED, "Refund verified", now);
        } else if (attempt.getStatus() == PaymentStatus.REFUND_PENDING) {
            return;
        } else if ("captured".equals(result.status()) && Boolean.TRUE.equals(result.captured())) {
            String issue = null;
            if (result.refunded() == null || result.refunded() != 0 || !quote.currency().equals(result.currency()) ||
                    result.price().compareTo(quote.totalAmount()) != 0) {
                issue = "Amount, refund or currency mismatch";
            } else if (booking.statusAt(now) != BookingStatus.PENDING_PAYMENT ||
                    quote.startDate().isBefore(LocalDate.now(clock)) || shop.isEmpty() || vehicle.isDeleted()) {
                issue = "Reservation inactive or already paid";
            } else if (bookings.conflicts(vehicleId, booking.getBookingReference(),
                    quote.startDate(), quote.endDate(), now) > 0) {
                issue = "Overlapping reservation";
            }
            if (issue == null) {
                booking.confirm(now);
                attempt.record(PaymentStatus.SUCCESS, null, now);
                notifications.save(new EmailNotification(booking, now));
            } else {
                attempt.record(PaymentStatus.REFUND_PENDING, issue, now);
            }
        } else if ("failed".equals(result.status())) {
            attempt.record(PaymentStatus.FAILED, "Payment failed", now);
        } else if (attempt.getStatus() != PaymentStatus.FAILED) {
            attempt.record(PaymentStatus.PENDING, "Awaiting capture", now);
        }
        payments.save(attempt);
    }
}
