package com.zenvia.rental.payment.dto;

import com.zenvia.rental.payment.enums.PaymentStatus;
import java.math.BigDecimal;

public record PaymentView(String reference, String paymentId, BigDecimal amount,
                          String currency, PaymentStatus status, String reason) {}
