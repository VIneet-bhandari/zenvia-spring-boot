package com.zenvia.rental.payment.entity;

import com.zenvia.rental.booking.entity.Booking;
import com.zenvia.rental.payment.dto.GatewayPayment;
import com.zenvia.rental.payment.enums.PaymentStatus;
import jakarta.persistence.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "payments")
public class Payment {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private Booking booking;
    private String gatewayOrderId;
    private String gatewayPaymentId;
    @Column(precision = 16, scale = 2)
    private BigDecimal amount;
    private String currency;
    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    private PaymentStatus status = PaymentStatus.PENDING;
    private String reason;
    private Instant verifiedAt;
    @CreationTimestamp private Instant createdAt;
    @UpdateTimestamp private Instant updatedAt;

    protected Payment() {}

    public Payment(Booking booking, GatewayPayment payment) {
        this.booking = booking;
        this.gatewayOrderId = payment.orderId();
        this.gatewayPaymentId = payment.id();
        this.amount = payment.price();
        this.currency = payment.currency();
    }

    public void record(PaymentStatus status, String reason, Instant now) {
        this.status = status;
        this.reason = reason;
        this.verifiedAt = now;
    }

    public String getGatewayOrderId() { return gatewayOrderId; }
    public PaymentStatus getStatus() { return status; }
}
