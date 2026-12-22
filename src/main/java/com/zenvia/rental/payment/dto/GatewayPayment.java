package com.zenvia.rental.payment.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.math.BigDecimal;

@JsonIgnoreProperties(ignoreUnknown = true)
public record GatewayPayment(String id, @JsonProperty("order_id") String orderId,
                             long amount, String currency, String status, Boolean captured,
                             @JsonProperty("amount_refunded") Long refunded) {
    public BigDecimal price() { return BigDecimal.valueOf(amount, 2); }
}
