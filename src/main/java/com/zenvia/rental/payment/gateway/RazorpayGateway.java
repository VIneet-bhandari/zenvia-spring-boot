package com.zenvia.rental.payment.gateway;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.zenvia.rental.payment.dto.GatewayPayment;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.core.JacksonException;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.io.IOException;
import java.net.URI;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.*;

@Component
public class RazorpayGateway {
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Order(String id, String receipt, long amount, String currency, String status) {}
    @JsonIgnoreProperties(ignoreUnknown = true)
    record Orders(List<Order> items) {}
    @JsonIgnoreProperties(ignoreUnknown = true)
    record Attempts(List<GatewayPayment> items) {}

    private final ObjectMapper json;
    private final String keyId;
    private final String secret;
    private final String webhookSecret;
    private final URI api;
    private final HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(4)).build();

    @Autowired
    public RazorpayGateway(ObjectMapper json, @Value("${RAZORPAY_KEY_ID:}") String keyId,
                           @Value("${RAZORPAY_KEY_SECRET:}") String secret,
                           @Value("${RAZORPAY_WEBHOOK_SECRET:}") String webhookSecret) {
        this(json, keyId, secret, webhookSecret, URI.create("https://api.razorpay.com/v1/"));
    }

    RazorpayGateway(ObjectMapper json, String keyId, String secret, String webhookSecret, URI api) {
        this.json = json;
        this.keyId = keyId;
        this.secret = secret;
        this.webhookSecret = webhookSecret;
        this.api = api;
        if (!keyId.isBlank() && !keyId.startsWith("rzp_test_")) {
            throw new IllegalStateException("Only Razorpay test keys are allowed");
        }
    }

    public boolean enabled() { return keyId.startsWith("rzp_test_") && !secret.isBlank(); }
    public String keyId() { return keyId; }

    public void requireEnabled() {
        if (!enabled()) throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Test checkout is disabled.");
    }

    public Order create(String reference, long amount) {
        return call("orders", Map.of("receipt", reference, "amount", amount, "currency", "INR"), Order.class);
    }

    public Optional<Order> recover(String reference) {
        var orders = call("orders?receipt=" + reference, null, Orders.class);
        return orders.items().stream().filter(order -> reference.equals(order.receipt())).findFirst();
    }

    public GatewayPayment fetch(String id) {
        requirePaymentId(id);
        var payment = call("payments/" + id, null, GatewayPayment.class);
        if (!id.equals(payment.id())) throw new ResponseStatusException(HttpStatus.BAD_GATEWAY);
        return payment;
    }

    public List<GatewayPayment> attempts(String orderId) {
        return call("orders/" + orderId + "/payments", null, Attempts.class).items();
    }

    private <T> T call(String path, Object body, Class<T> type) {
        requireEnabled();
        String auth = Base64.getEncoder().encodeToString((keyId + ":" + secret).getBytes(StandardCharsets.UTF_8));
        var request = HttpRequest.newBuilder(api.resolve(path)).timeout(Duration.ofSeconds(8))
                .header("Authorization", "Basic " + auth).header("Content-Type", "application/json");
        try {
            if (body != null) request.POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body)));
            var response = client.send(request.build(), HttpResponse.BodyHandlers.ofByteArray());
            if (response.statusCode() / 100 != 2) {
                String code = switch (response.statusCode()) {
                    case 401 -> "gateway_auth";
                    case 403 -> "gateway_denied";
                    case 429 -> "gateway_busy";
                    default -> "gateway_rejected";
                };
                throw gatewayFailure(code);
            }
            return json.readValue(response.body(), type);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Payment check interrupted.");
        } catch (IOException | JacksonException failure) {
            throw gatewayFailure(failure instanceof IOException ? "gateway_connection" : "gateway_response");
        }
    }

    private static ResponseStatusException gatewayFailure(String code) {
        var error = new ResponseStatusException(HttpStatus.BAD_GATEWAY,
                "Razorpay unavailable. Check payment status before retrying.");
        error.getBody().setProperty("code", code);
        return error;
    }

    public void verifyCheckout(String storedOrder, String paymentId, String signature) {
        requireEnabled();
        requirePaymentId(paymentId);
        verify(secret, (storedOrder + "|" + paymentId).getBytes(StandardCharsets.UTF_8), signature);
    }

    public String webhookPayment(byte[] raw, String signature) {
        requireEnabled();
        if (webhookSecret.isBlank()) throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE);
        verify(webhookSecret, raw, signature);
        try {
            var event = json.readTree(raw);
            String type = event.path("event").asString("");
            if (!Set.of("payment.captured", "payment.failed", "payment.authorized", "order.paid").contains(type)) {
                return null;
            }
            String id = event.path("payload").path("payment").path("entity").path("id").asString("");
            requirePaymentId(id);
            return id;
        } catch (JacksonException invalid) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        }
    }

    private static void requirePaymentId(String id) {
        if (id == null || !id.matches("pay_[A-Za-z0-9]{1,60}")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid payment identifier.");
        }
    }

    private static void verify(String key, byte[] body, String signature) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(key.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            if (signature == null || !signature.matches("[0-9a-fA-F]{64}") ||
                    !MessageDigest.isEqual(mac.doFinal(body), HexFormat.of().parseHex(signature))) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid payment signature.");
            }
        } catch (GeneralSecurityException failure) {
            throw new IllegalStateException("Signature verification unavailable", failure);
        }
    }
}
