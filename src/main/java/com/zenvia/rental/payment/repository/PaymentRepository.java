package com.zenvia.rental.payment.repository;

import com.zenvia.rental.payment.entity.Payment;
import com.zenvia.rental.payment.dto.PaymentView;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import java.util.List;
import java.util.Optional;

public interface PaymentRepository extends Repository<Payment, Long> {
    Payment save(Payment payment);
    Optional<Payment> findByGatewayPaymentId(String paymentId);

    String SUMMARY = """
            select new com.zenvia.rental.payment.dto.PaymentView(b.bookingReference,
                p.gatewayPaymentId, p.amount, p.currency, p.status, p.reason)
            from Payment p join p.booking b
            """;

    @Query(SUMMARY + " where b.bookingReference = :reference and b.customer.id = :customerId order by p.id desc")
    List<PaymentView> history(String reference, Long customerId);

    @Query(SUMMARY + " where p.status = REFUND_PENDING order by p.id desc")
    List<PaymentView> exceptions();
}
