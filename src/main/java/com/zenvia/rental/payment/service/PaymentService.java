package com.zenvia.rental.payment.service;

import com.zenvia.rental.booking.repository.BookingRepository;
import com.zenvia.rental.payment.dto.Checkout;
import com.zenvia.rental.payment.dto.GatewayPayment;
import com.zenvia.rental.payment.gateway.RazorpayGateway;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class PaymentService {
    private final PaymentTransactions transactions;
    private final BookingRepository bookings;
    private final RazorpayGateway gateway;

    public PaymentService(PaymentTransactions transactions, BookingRepository bookings, RazorpayGateway gateway) {
        this.transactions = transactions;
        this.bookings = bookings;
        this.gateway = gateway;
    }

    // All external calls run outside database transactions.
    public Checkout checkout(String reference, Long customer) {
        gateway.requireEnabled();
        var plan = transactions.prepare(reference, customer);
        String orderId = plan.orderId();
        if (orderId == null) {
            // Reuse the same receipt after an interrupted request. Only one caller may retry.
            var order = plan.create() ? gateway.create(plan.reference(), plan.amount())
                    : gateway.recover(plan.reference()).orElseGet(() -> {
                        if (!transactions.retryAfterLookup(plan.reference(), customer)) {
                            throw new ResponseStatusException(HttpStatus.CONFLICT, "Order pending. Retry in 30 seconds.");
                        }
                        return gateway.create(plan.reference(), plan.amount());
                    });
            if (!plan.reference().equals(order.receipt()) || order.amount() != plan.amount() ||
                    !"INR".equals(order.currency()) || order.id() == null ||
                    !order.id().matches("order_[A-Za-z0-9]{1,58}") || !"created".equals(order.status())) {
                throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Unexpected order response.");
            }
            orderId = order.id();
            transactions.attach(reference, customer, orderId);
        }
        return new Checkout(gateway.keyId(), orderId, plan.amount(), "INR");
    }

    private String ownedOrder(String reference, Long customer) {
        var booking = bookings.findByBookingReferenceAndCustomer_Id(reference, customer)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        if (booking.getGatewayOrderId() == null) throw new ResponseStatusException(HttpStatus.CONFLICT);
        return booking.getGatewayOrderId();
    }

    public void verify(String reference, Long customer, String paymentId, String signature) {
        String stored = ownedOrder(reference, customer);
        gateway.verifyCheckout(stored, paymentId, signature);
        apply(stored, gateway.fetch(paymentId));
    }

    public void refresh(String reference, Long customer) {
        String stored = ownedOrder(reference, customer);
        for (var payment : gateway.attempts(stored)) apply(stored, payment);
    }

    private void apply(String expected, GatewayPayment payment) {
        if (!expected.equals(payment.orderId())) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        transactions.settle(payment);
    }

    public void webhook(byte[] raw, String signature) {
        String id = gateway.webhookPayment(raw, signature);
        if (id != null) transactions.settle(gateway.fetch(id));
    }

    public void reconcile(String paymentId) {
        transactions.settle(gateway.fetch(paymentId));
    }
}
