package com.zenvia.rental.payment.dto;

public record Checkout(String keyId, String orderId, long amount, String currency) {}
