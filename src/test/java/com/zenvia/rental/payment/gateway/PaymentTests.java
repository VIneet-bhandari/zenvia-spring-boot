package com.zenvia.rental.payment.gateway;

import com.sun.net.httpserver.HttpServer;
import com.zenvia.rental.booking.enums.BookingStatus;
import com.zenvia.rental.booking.service.ReservationService;
import com.zenvia.rental.payment.service.PaymentService;
import com.zenvia.rental.booking.scheduler.ReservationExpiry;
import com.zenvia.rental.notification.scheduler.ConfirmationWorker;
import com.zenvia.rental.notification.service.DeliveryQueue;
import com.zenvia.rental.notification.repository.NotificationRepository;
import org.springframework.data.domain.Pageable;
import com.zenvia.rental.shop.service.ShopService;
import com.zenvia.rental.user.repository.UserRepository;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.mail.javamail.JavaMailSender;
import jakarta.mail.internet.MimeMessage;
import java.io.ByteArrayInputStream;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.ObjectMapper;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.net.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import static java.nio.charset.StandardCharsets.UTF_8;
import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = "spring.mail.username=sender@example.org")
@ActiveProfiles("test")
@AutoConfigureMockMvc
class PaymentTests {
    private static final String SECRET = "fixture-api-secret";
    private static final String WEBHOOK = "fixture-webhook-secret";
    private static final AtomicInteger IDS = new AtomicInteger(120000);
    private static final AtomicInteger orders = new AtomicInteger();
    private static HttpServer server;
    private static volatile String attempt;
    private static volatile String lastOrder;
    private static volatile boolean loseResponse;
    private static volatile boolean rejectKey;

    @TestConfiguration
    static class Simulator {
        @Bean(destroyMethod = "close")
        TestMailbox mailbox() throws Exception { return new TestMailbox(); }

        @Bean
        JavaMailSender mailSender(TestMailbox mailbox) {
            var sender = new JavaMailSenderImpl();
            sender.setHost("127.0.0.1");
            sender.setPort(mailbox.port());
            sender.getJavaMailProperties().setProperty("mail.smtp.timeout", "4000");
            return sender;
        }

        @Bean @Primary
        RazorpayGateway gateway(ObjectMapper mapper) throws Exception {
            server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            server.createContext("/", exchange -> {
                try (exchange) {
                    if (rejectKey) {
                        exchange.sendResponseHeaders(401, -1);
                        return;
                    }
                    String path = exchange.getRequestURI().getPath();
                    String response;
                    if (path.equals("/orders") && exchange.getRequestMethod().equals("POST")) {
                        int n = orders.incrementAndGet();
                        var body = mapper.readTree(exchange.getRequestBody().readAllBytes());
                        lastOrder = mapper.writeValueAsString(Map.of("id", "order_" + n,
                                "amount", body.get("amount"), "currency", body.get("currency"),
                                "receipt", body.get("receipt"), "status", "created"));
                        if (loseResponse) {
                            loseResponse = false;
                            exchange.sendResponseHeaders(503, -1);
                            return;
                        }
                        response = lastOrder;
                    } else if (path.equals("/orders")) {
                        response = "{\"items\":[" + lastOrder + "]}";
                    } else if (path.endsWith("/payments")) {
                        response = "{\"items\":[" + attempt + "]}";
                    } else {
                        response = attempt;
                    }
                    byte[] bytes = response.getBytes(UTF_8);
                    exchange.sendResponseHeaders(200, bytes.length);
                    exchange.getResponseBody().write(bytes);
                }
            });
            server.start();
            return new RazorpayGateway(mapper, "rzp_test_fixture", SECRET, WEBHOOK,
                    URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/"));
        }
    }

    @AfterAll static void stop() { if (server != null) server.stop(0); }

    @Autowired PaymentService payments;
    @Autowired ReservationService reservations;
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired Clock clock;
    @Autowired ObjectMapper json;
    @Autowired TestMailbox mailbox;
    @Autowired ConfirmationWorker worker;
    @Autowired DeliveryQueue queue;
    @Autowired NotificationRepository notifications;
    @Autowired ReservationExpiry scheduler;
    @Autowired ShopService shops;
    @Autowired UserRepository users;

    private final long id = IDS.incrementAndGet();
    private final String email = "test" + id + "@example.org";
    private final String payment = "pay_" + id;
    private String reference;
    private String order;
    private String path;
    private LocalDate day;

    @BeforeEach
    void setup() {
        mailbox.reset();
        day = LocalDate.now(clock).plusDays(1);
        jdbc.update("""
            INSERT INTO users(id,full_name,email,password_hash,phone_number,account_role,email_verified,created_at,updated_at)
            VALUES (?,'Rider',?,'hash','9876543210','CUSTOMER',true,now(),now()),
                   (?,'Owner',?,'hash','9876543210','SHOP_OWNER',true,now(),now())
            """, id, email, id + 1000, "owner" + email);
        jdbc.update("""
            INSERT INTO customer_profiles(user_id,licence_ciphertext,licence_expiry,created_at,updated_at)
            VALUES (?,'test',?,now(),now())
            """, id, day.plusDays(30));
        jdbc.update("""
            INSERT INTO shops(id,owner_id,name,description,address,city,state,postal_code,contact_number,
                              approval_status,created_at,updated_at)
            VALUES (?,?,'Rental','Shop','Road','Pune','MH','411001','9876543210','APPROVED',now(),now())
            """, id, id + 1000);
        jdbc.update("""
            INSERT INTO vehicles(id,shop_id,name,vehicle_type,registration_number,engine_capacity_cc,engine_details,
                                 description,daily_price,created_at,updated_at)
            VALUES (?,?,'Tourer','BIKE',?,125,'engine','city ride',799.95,now(),now())
            """, id, id, "TN" + id);
        reference = reservations.reserve(id, id, day, day.plusDays(1));
        path = "/customer/payments/" + reference;
    }

    private void order() {
        order = payments.checkout(reference, id).orderId();
        captured(payment, order, 159990, "INR");
    }

    private void captured(String payId, String orderId, long amount, String currency) {
        attempt = json.writeValueAsString(Map.of("id", payId, "order_id", orderId, "amount", amount,
                "currency", currency, "captured", true, "status", "captured", "amount_refunded", 0));
    }

    private static String sign(String key, String message) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(key.getBytes(UTF_8), "HmacSHA256"));
        return HexFormat.of().formatHex(mac.doFinal(message.getBytes(UTF_8)));
    }

    private String event() {
        return "{ \"event\": \"payment.captured\", \"payload\":{\"payment\":{\"entity\":{\"id\":\"" + payment + "\"}}}}";
    }

    private BookingStatus bookingState() { return reservations.details(id, reference).status(); }

    @Test
    void checkoutReportsRejectedCredentials() throws Exception {
        rejectKey = true;
        try {
            mvc.perform(post(path + "/order").with(user(email).roles("CUSTOMER")).with(csrf()))
                    .andExpect(status().isBadGateway()).andExpect(jsonPath("$.code").value("gateway_auth"));
        } finally {
            rejectKey = false;
        }
    }

    @Test
    void checkoutIsOwnedAndServerPriced() throws Exception {
        var customer = user(email).roles("CUSTOMER");
        mvc.perform(get("/customer/reservations/" + reference).with(customer))
                .andExpect(content().string(containsString("checkout.razorpay.com")));
        mvc.perform(post(path + "/order").with(customer)).andExpect(status().isForbidden());
        mvc.perform(post(path + "/order").with(customer).with(csrf()).param("amount", "1"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.amount").value(159990))
                .andExpect(jsonPath("$.keyId").value("rzp_test_fixture"));
        assertThrows(ResponseStatusException.class, () -> payments.checkout(reference, id + 1));
        order();
        mvc.perform(post(path + "/verify").with(customer).with(csrf()).param("paymentId", payment)
                .param("signature", sign(SECRET, order + "|" + payment))).andExpect(status().isNoContent());
        assertEquals(BookingStatus.CONFIRMED, bookingState());
        assertThrows(ResponseStatusException.class, () -> payments.checkout(reference, id));
    }

    @Test
    void webhookAuthenticatesOriginalBytesAndConfirmsWithoutBrowser() throws Exception {
        order();
        String signature = sign(WEBHOOK, event());
        mvc.perform(post("/webhooks/razorpay").contentType("application/json").content(event() + " ")
                .header("X-Razorpay-Signature", signature)).andExpect(status().isBadRequest());
        assertEquals(BookingStatus.PENDING_PAYMENT, bookingState());
        mvc.perform(post("/webhooks/razorpay").contentType("application/json").content(event())
                .header("X-Razorpay-Signature", signature)).andExpect(status().isNoContent());
        assertEquals(BookingStatus.CONFIRMED, bookingState());
    }

    @Test
    void rejectsIncorrectSignatureAndWrongOrder() throws Exception {
        order();
        assertThrows(ResponseStatusException.class, () -> payments.verify(reference, id, payment, "invalid"));
        captured(payment, "order_other", 159990, "INR");
        String signature = sign(SECRET, order + "|" + payment);
        assertThrows(ResponseStatusException.class, () -> payments.verify(reference, id, payment, signature));
        assertEquals(BookingStatus.PENDING_PAYMENT, bookingState());
    }

    @Test
    void simultaneousCallbackAndWebhooksConfirmOnce() throws Exception {
        order();
        String signature = sign(SECRET, order + "|" + payment);
        String webhookSignature = sign(WEBHOOK, event());
        var barrier = new CyclicBarrier(3);
        try (var pool = Executors.newFixedThreadPool(3)) {
            List<Future<?>> tasks = new ArrayList<>();
            for (int i = 0; i < 3; i++) {
                boolean callback = i == 0;
                tasks.add(pool.submit(() -> {
                    barrier.await(5, TimeUnit.SECONDS);
                    if (callback) payments.verify(reference, id, payment, signature);
                    else payments.webhook(event().getBytes(UTF_8), webhookSignature);
                    return null;
                }));
            }
            for (var task : tasks) task.get(20, TimeUnit.SECONDS);
        }
        assertEquals(BookingStatus.CONFIRMED, bookingState());
        assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM payments WHERE gateway_order_id=?", Integer.class, order));
        assertEquals(1, notificationCount());
        captured(payment + "extra", order, 159990, "INR");
        payments.refresh(reference, id);
        assertEquals("REFUND_PENDING", paymentStatus(payment + "extra"));
    }

    private String paymentStatus(String payId) {
        return jdbc.queryForObject("SELECT status FROM payments WHERE gateway_payment_id=?", String.class, payId);
    }

    @Test
    void failedAndAuthorizedAttemptsDoNotConfirm() {
        order();
        for (String state : List.of("failed", "authorized")) {
            attempt = json.writeValueAsString(Map.of("id", payment + state, "order_id", order, "amount", 159990,
                    "currency", "INR", "status", state, "captured", false));
            payments.refresh(reference, id);
            assertEquals(BookingStatus.PENDING_PAYMENT, bookingState());
        }
        assertEquals("FAILED", paymentStatus(payment + "failed"));
        assertEquals("PENDING", paymentStatus(payment + "authorized"));
        assertEquals(0, notificationCount());
        captured(payment + "authorized", order, 159990, "INR");
        payments.refresh(reference, id);
        assertEquals(BookingStatus.CONFIRMED, bookingState());
    }

    @Test
    void capturedMismatchesRequireReview() {
        order();
        captured(payment, order, 100, "INR");
        payments.refresh(reference, id);
        captured(payment + "usd", order, 159990, "USD");
        payments.refresh(reference, id);
        assertEquals("REFUND_PENDING", paymentStatus(payment));
        assertEquals("REFUND_PENDING", paymentStatus(payment + "usd"));
        assertEquals(BookingStatus.PENDING_PAYMENT, bookingState());
    }

    @Test
    void lateCaptureNeverTakesReplacementReservation() {
        order();
        jdbc.update("UPDATE bookings SET expires_at=? WHERE booking_reference=?",
                java.sql.Timestamp.from(clock.instant().minusSeconds(1)), reference);
        String replacement = reservations.reserve(id, id, day, day.plusDays(1));
        payments.refresh(reference, id);
        assertEquals(BookingStatus.EXPIRED, bookingState());
        assertEquals(BookingStatus.PENDING_PAYMENT, reservations.details(id, replacement).status());
        assertEquals("REFUND_PENDING", paymentStatus(payment));
        attempt = json.writeValueAsString(Map.of("id", payment, "order_id", order, "amount", 159990,
                "currency", "INR", "status", "refunded", "amount_refunded", 159990));
        payments.reconcile(payment);
        assertEquals("REFUNDED", paymentStatus(payment));
    }

    @Test
    void lostResponseRecoversSameOrder() {
        int before = orders.get();
        loseResponse = true;
        assertThrows(ResponseStatusException.class, () -> payments.checkout(reference, id));
        order();
        assertEquals(order, payments.checkout(reference, id).orderId());
        assertEquals(before + 1, orders.get());
    }

    @Test
    void anotherCustomerCannotVerifyOrRefreshTheOrder() throws Exception {
        order();
        String signature = sign(SECRET, order + "|" + payment);
        assertThrows(ResponseStatusException.class, () -> payments.verify(reference, id + 1, payment, signature));
        assertThrows(ResponseStatusException.class, () -> payments.refresh(reference, id + 1));
        mvc.perform(get("/admin/payments").with(user(email).roles("CUSTOMER"))).andExpect(status().isForbidden());
        assertEquals(BookingStatus.PENDING_PAYMENT, bookingState());
    }

    @Test
    void overlappingConfirmationRequiresReview() throws Exception {
        order();
        jdbc.update("""
            INSERT INTO bookings(booking_reference,customer_id,vehicle_id,start_date,end_date,total_days,
                                 daily_price,total_amount,currency,status,created_at,updated_at)
            VALUES (?,?,?,?,?,1,799.95,799.95,'INR','CONFIRMED',now(),now())
            """, UUID.randomUUID().toString(), id, id, day, day);
        payments.refresh(reference, id);
        assertEquals("REFUND_PENDING", paymentStatus(payment));
        mvc.perform(get("/admin/payments").with(user("reviewer").roles("ADMIN")))
                .andExpect(content().string(containsString(payment)));
        assertEquals(BookingStatus.PENDING_PAYMENT, bookingState());
    }

    @Test
    void confirmationDeliveredOnceWithRentalAndPaymentDetails() throws Exception {
        order();
        payments.refresh(reference, id);
        Long row = notificationId();
        assertTrue(notifications.due(clock.instant(), Pageable.unpaged()).contains(row));
        worker.deliver(row);
        worker.deliver(row);
        assertFalse(notifications.due(clock.instant(), Pageable.unpaged()).contains(row));
        assertEquals("SENT", notificationStatus(row));
        assertEquals(1, mailbox.messages.size());
        var message = new MimeMessage((jakarta.mail.Session) null,
                new ByteArrayInputStream(mailbox.messages.getFirst()));
        assertEquals(email, message.getAllRecipients()[0].toString());
        assertTrue(message.getSubject().contains(reference));
        String html = (String) message.getContent();
        for (String text : List.of("Rider", "Rental", "Road", "9876543210", "Tourer", "TN" + id,
                day.toString(), day.plusDays(1).toString(), "799.95", "1599.90", payment, reference,
                "wonderful journey", "Test Mode")) {
            assertTrue(html.contains(text), text);
        }
    }

    @Test
    void failedSmtpDoesNotUndoPaymentAndWorkerRecovers() {
        order();
        payments.refresh(reference, id);
        Long row = notificationId();
        mailbox.reject = true;
        worker.deliver(row);
        assertEquals("PENDING", notificationStatus(row));
        assertEquals(BookingStatus.CONFIRMED, bookingState());
        assertEquals("SUCCESS", paymentStatus(payment));
        mailbox.reject = false;
        worker.deliver(row);
        assertTrue(mailbox.messages.isEmpty());
        makeDue(row);
        worker.deliver(row);
        assertEquals("SENT", notificationStatus(row));
        assertEquals(1, mailbox.messages.size());
        assertEquals(2, jdbc.queryForObject("SELECT attempt_count FROM email_notifications WHERE id=?", Integer.class, row));
    }

    @Test
    void claimsAreExclusiveAndAbandonedAttemptsCanBeRetried() {
        order();
        payments.refresh(reference, id);
        Long row = notificationId();
        assertEquals(1, queue.claim(row));
        assertEquals(0, queue.claim(row));
        makeDue(row);
        assertEquals(2, queue.claim(row));
        queue.finish(row, 1, true);
        assertEquals("PROCESSING", notificationStatus(row));
        queue.finish(row, 2, false);
        for (int i = 3; i <= 5; i++) {
            makeDue(row);
            assertEquals(i, queue.claim(row));
            queue.finish(row, i, false);
        }
        assertEquals("FAILED", notificationStatus(row));
        assertEquals(0, queue.claim(row));
    }

    @Test
    void roleScopedHistorySurvivesShopDeletion() throws Exception {
        order();
        payments.refresh(reference, id);
        var owner = users.findById(id + 1000).orElseThrow();
        shops.delete(owner, id);
        String other = "other" + email;
        String admin = "admin" + email;
        String rider = "another" + email;
        jdbc.update("""
            INSERT INTO users(id,full_name,email,password_hash,phone_number,account_role,created_at,updated_at)
            VALUES (?,'Owner',?,'hash','9999999999','SHOP_OWNER',now(),now()),
                   (?,'Admin',?,'hash',null,'ADMIN',now(),now()),(?,'Rider',?,'hash',null,'CUSTOMER',now(),now())
            """, id + 2000, other, id + 3000, admin, id + 4000, rider);
        mvc.perform(get("/owner/bookings").with(user(owner.getEmail()).roles("SHOP_OWNER")))
                .andExpect(status().isOk()).andExpect(content().string(containsString(reference)));
        mvc.perform(get("/owner/bookings").param("ownerId", owner.getId().toString()).with(user(other).roles("SHOP_OWNER")))
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString(reference))));
        mvc.perform(get("/admin/bookings").with(user(admin).roles("ADMIN")))
                .andExpect(content().string(containsString(reference)))
                .andExpect(content().string(containsString("Confirmation email")));
        mvc.perform(get("/admin/bookings").with(user(owner.getEmail()).roles("SHOP_OWNER")))
                .andExpect(status().isForbidden());
        mvc.perform(get("/customer/reservations?view=upcoming").with(user(email).roles("CUSTOMER")))
                .andExpect(content().string(containsString(reference)));
        mvc.perform(get("/customer/reservations").with(user(rider).roles("CUSTOMER")))
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString(reference))));
        worker.deliver(notificationId());
        assertEquals(1, mailbox.messages.size());
    }

    @Test
    void rentalCompletesOnlyAfterItsLastDay() throws Exception {
        order();
        payments.refresh(reference, id);
        LocalDate today = LocalDate.now(clock);
        jdbc.update("UPDATE bookings SET start_date=?,end_date=? WHERE booking_reference=?",
                today.minusDays(1), today, reference);
        scheduler.completeRentals();
        assertEquals(BookingStatus.CONFIRMED, bookingState());
        jdbc.update("UPDATE bookings SET start_date=?,end_date=? WHERE booking_reference=?",
                today.minusDays(2), today.minusDays(1), reference);
        scheduler.completeRentals();
        assertEquals(BookingStatus.COMPLETED, bookingState());
        mvc.perform(get("/customer/reservations?view=past").with(user(email).roles("CUSTOMER")))
                .andExpect(content().string(containsString(reference)));
    }

    private int notificationCount() {
        return jdbc.queryForObject("SELECT count(*) FROM email_notifications n JOIN bookings b ON b.id=n.booking_id WHERE b.booking_reference=?",
                Integer.class, reference);
    }

    private Long notificationId() {
        return jdbc.queryForObject("SELECT n.id FROM email_notifications n JOIN bookings b ON b.id=n.booking_id WHERE b.booking_reference=?",
                Long.class, reference);
    }

    private String notificationStatus(Long row) {
        return jdbc.queryForObject("SELECT status FROM email_notifications WHERE id=?", String.class, row);
    }

    private void makeDue(Long row) {
        jdbc.update("UPDATE email_notifications SET next_attempt_at=? WHERE id=?",
                java.sql.Timestamp.from(clock.instant().minusSeconds(1)), row);
    }

    @Test
    void liveKeysAreRejected() {
        assertThrows(IllegalStateException.class, () -> new RazorpayGateway(json, "rzp_live_fixture", SECRET, WEBHOOK));
    }
}
