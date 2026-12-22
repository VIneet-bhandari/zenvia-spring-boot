package com.zenvia.rental;

import com.zenvia.rental.booking.enums.BookingStatus;
import com.zenvia.rental.booking.scheduler.ReservationExpiry;
import com.zenvia.rental.booking.service.ReservationService;
import com.zenvia.rental.shop.service.ShopService;
import com.zenvia.rental.user.repository.UserRepository;
import com.zenvia.rental.vehicle.service.VehicleService;
import com.zenvia.rental.vehicle.service.DuplicateRegistrationException;
import com.zenvia.rental.vehicle.dto.VehicleRequest;
import com.zenvia.rental.vehicle.enums.VehicleType;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.server.ResponseStatusException;

import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicLong;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {"zenvia.booking.require-verified-email=false", "spring.datasource.hikari.maximum-pool-size=24"})
@ActiveProfiles("test")
@AutoConfigureMockMvc
class ReservationTests {
    @Autowired JdbcTemplate jdbc;
    @Autowired MockMvc mvc;
    @Autowired ReservationService reservations;
    @Autowired ReservationExpiry expiry;
    @Autowired VehicleService vehicles;
    @Autowired ShopService shops;
    @Autowired UserRepository users;
    @Autowired Clock clock;
    @Autowired PlatformTransactionManager transactions;

    private static final AtomicLong IDS = new AtomicLong(91000);
    private final long id = IDS.getAndAdd(100);
    private final long customer = id + 1;
    private LocalDate start;

    private String email(long userId) { return "hold" + userId + "@example.org"; }

    private void account(long userId, boolean owner) {
        jdbc.update("""
            INSERT INTO users(id,full_name,email,password_hash,phone_number,account_role,created_at,updated_at)
            VALUES (?,'Example',?,'hash','9876543210',?,now(),now())
            """, userId, email(userId), owner ? "SHOP_OWNER" : "CUSTOMER");
        if (!owner) {
            jdbc.update("""
                INSERT INTO customer_profiles(user_id,licence_ciphertext,licence_expiry,created_at,updated_at)
                VALUES (?,'test',?,now(),now())
                """, userId, start.plusDays(40));
        }
    }

    @BeforeEach
    void setup() {
        start = LocalDate.now(clock).plusDays(1);
        account(id, true);
        account(customer, false);
        account(customer + 1, false);
        jdbc.update("""
            INSERT INTO shops(id,owner_id,name,description,address,city,state,postal_code,contact_number,
                              approval_status,created_at,updated_at)
            VALUES (?,?,'Rental','Shop','Road','Pune','MH','411001','9876543210','APPROVED',now(),now())
            """, id, id);
        for (long vehicle : List.of(id, id + 1)) {
            jdbc.update("""
                INSERT INTO vehicles(id,shop_id,name,vehicle_type,registration_number,engine_capacity_cc,engine_details,
                                     description,daily_price,created_at,updated_at)
                VALUES (?,?,'Tourer','BIKE',?,125,'engine','city ride',799.95,now(),now())
                """, vehicle, id, "MH" + vehicle);
        }
    }

    @Test
    void twentyCustomersCompeteForOneVehicle() throws Exception {
        for (int i = 2; i < 20; i++) account(customer + i, false);
        var ready = new CyclicBarrier(20);
        List<Future<Integer>> attempts = new ArrayList<>();
        try (var executor = Executors.newFixedThreadPool(20)) {
            for (int i = 0; i < 20; i++) {
                long customerId = customer + i;
                attempts.add(executor.submit(() -> {
                    ready.await(15, TimeUnit.SECONDS);
                    try {
                        reservations.reserve(customerId, id, start, start.plusDays(3));
                        return 201;
                    } catch (ResponseStatusException e) {
                        return e.getStatusCode().value();
                    }
                }));
            }
            List<Integer> results = new ArrayList<>();
            for (var attempt : attempts) results.add(attempt.get(30, TimeUnit.SECONDS));
            assertEquals(1, Collections.frequency(results, 201));
            assertEquals(19, Collections.frequency(results, 409));
        }
        assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM bookings WHERE vehicle_id=?", Integer.class, id));
    }

    @Test
    void quoteRecheckedAndDetailsPrivate() throws Exception {
        var rider = user(email(customer)).roles("CUSTOMER");
        String path = "/customer/reservations";
        mvc.perform(get("/vehicles/" + id).with(rider)).andExpect(content().string(containsString("Reserve for 10 minutes")));
        mvc.perform(post(path).with(rider)).andExpect(status().isForbidden());
        mvc.perform(post(path).with(csrf()).with(user(email(id)).roles("SHOP_OWNER"))).andExpect(status().isForbidden());
        var result = mvc.perform(post(path).with(rider).with(csrf()).param("vehicleId", "" + id)
                        .param("customerId", "" + (customer + 1)).param("totalAmount", "1")
                        .param("start", start.toString()).param("end", start.plusDays(1).toString()))
                .andExpect(status().is3xxRedirection()).andReturn();
        String url = result.getResponse().getRedirectedUrl();
        assertNotNull(url);
        mvc.perform(get(url).with(rider)).andExpect(status().isOk())
                .andExpect(content().string(containsString("1599.90")))
                .andExpect(content().string(containsString("countdown")));
        mvc.perform(get(path).with(rider)).andExpect(content().string(containsString(url)));
        mvc.perform(get(url).with(user(email(customer + 1)).roles("CUSTOMER"))).andExpect(status().isNotFound());
        var hold = reservations.mine(customer).getFirst();
        assertTrue(Duration.between(clock.instant(), hold.expiresAt()).toSeconds() >= 580);
        assertTrue(hold.expiresAt().isBefore(clock.instant().plusSeconds(601)));
        mvc.perform(get("/vehicles/" + id + "/availability")).andExpect(jsonPath("$.unavailable.length()").value(2));
        mvc.perform(post(path).with(rider).with(csrf()).param("vehicleId", "" + id)
                        .param("start", start.plusDays(1).toString()).param("end", start.plusDays(3).toString()))
                .andExpect(status().isConflict());
    }

    @Test
    void rejectsInvalidDatesMissingPhoneAndExpiredLicence() {
        assertEquals(400, assertThrows(ResponseStatusException.class, () ->
                reservations.reserve(customer, id, start, start.plusDays(14))).getStatusCode().value());
        jdbc.update("UPDATE customer_profiles SET licence_expiry=? WHERE user_id=?", start, customer);
        assertEquals(403, assertThrows(ResponseStatusException.class, () ->
                reservations.reserve(customer, id, start, start.plusDays(1))).getStatusCode().value());
        jdbc.update("UPDATE users SET phone_number=NULL WHERE id=?", customer);
        assertThrows(ResponseStatusException.class, () -> reservations.reserve(customer, id, start, start));
        assertTrue(reservations.mine(customer).isEmpty());
    }

    @Test
    void expiryReleasesImmediatelyAndCleanupSkipsConfirmed() {
        String old = reservations.reserve(customer, id, start, start);
        long seconds = jdbc.queryForObject("""
                SELECT TIMESTAMPDIFF(SECOND, CURRENT_TIMESTAMP, expires_at)
                FROM bookings WHERE booking_reference=?
                """, Long.class, old);
        assertTrue(seconds >= 580 && seconds <= 601, "Database seconds remaining: " + seconds);
        jdbc.update("UPDATE bookings SET expires_at=? WHERE booking_reference=?",
                java.sql.Timestamp.from(clock.instant().minusSeconds(1)), old);
        assertEquals(BookingStatus.EXPIRED, reservations.details(customer, old).status());
        String next = reservations.reserve(customer + 1, id, start, start);
        jdbc.update("UPDATE bookings SET status='CONFIRMED', expires_at=? WHERE booking_reference=?",
                java.sql.Timestamp.from(clock.instant().minusSeconds(1)), next);
        expiry.expire();
        assertEquals("EXPIRED", jdbc.queryForObject("SELECT status FROM bookings WHERE booking_reference=?", String.class, old));
        assertEquals(BookingStatus.CONFIRMED, reservations.details(customer + 1, next).status());
        assertThrows(ResponseStatusException.class, () -> reservations.reserve(customer, id, start, start));
    }

    @Test
    void lockTimeoutReturnsRetryPageWithoutCreatingHold() throws Exception {
        // Hold the vehicle on a separate connection while the HTTP request waits for it.
        try (var connection = Objects.requireNonNull(jdbc.getDataSource()).getConnection()) {
            connection.setAutoCommit(false);
            try (var lock = connection.prepareStatement("SELECT id FROM vehicles WHERE id=? FOR UPDATE")) {
                lock.setLong(1, id);
                try (var result = lock.executeQuery()) {
                    assertTrue(result.next());
                }
                mvc.perform(post("/customer/reservations").with(user(email(customer)).roles("CUSTOMER"))
                                .with(csrf()).param("vehicleId", Long.toString(id))
                                .param("start", start.toString()).param("end", start.toString()))
                        .andExpect(status().isServiceUnavailable()).andExpect(view().name("booking/problem"));
            } finally {
                connection.rollback();
            }
        }
        assertTrue(reservations.mine(customer).isEmpty());
    }

    @Test
    void separateDatesAndVehiclesCanBeReservedConcurrently() throws Exception {
        account(customer + 2, false);
        var ready = new CyclicBarrier(3);
        try (var pool = Executors.newFixedThreadPool(3)) {
            List<Future<String>> results = new ArrayList<>();
            for (int i = 0; i < 3; i++) {
                long rider = customer + i;
                long vehicle = i == 2 ? id + 1 : id;
                var day = i == 1 ? start.plusDays(1) : start;
                results.add(pool.submit(() -> {
                    ready.await(5, TimeUnit.SECONDS);
                    return reservations.reserve(rider, vehicle, day, day);
                }));
            }
            for (var result : results) assertNotNull(result.get(15, TimeUnit.SECONDS));
        }
    }

    @Test
    void rollbackReleasesDatesAndKeepsNoBooking() {
        var transaction = new TransactionTemplate(transactions);
        transaction.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
        transaction.executeWithoutResult(status -> {
            reservations.reserve(customer, id, start, start);
            status.setRollbackOnly();
        });
        assertTrue(reservations.mine(customer).isEmpty());
        assertNotNull(reservations.reserve(customer + 1, id, start, start));
    }

    @Test
    void simultaneousDeletionLeavesNoLiveHold() throws Exception {
        var owner = users.findById(id).orElseThrow();
        var ready = new CyclicBarrier(2);
        try (var pool = Executors.newFixedThreadPool(2)) {
            var booking = pool.submit(() -> {
                ready.await(5, TimeUnit.SECONDS);
                try {
                    return reservations.reserve(customer, id, start, start);
                } catch (ResponseStatusException failure) {
                    assertEquals(404, failure.getStatusCode().value());
                    return null;
                }
            });
            var removal = pool.submit(() -> {
                ready.await(5, TimeUnit.SECONDS);
                vehicles.delete(owner, id, id);
                return true;
            });
            removal.get(20, TimeUnit.SECONDS);
            String reference = booking.get(20, TimeUnit.SECONDS);
            if (reference != null) assertEquals(BookingStatus.CANCELLED, reservations.details(customer, reference).status());
            assertTrue(vehicles.listing(id).isEmpty());
        }
    }

    @Test
    void confirmedRentalSurvivesDeletionAndPreventsRelisting() {
        var owner = users.findById(id).orElseThrow();
        String reference = reservations.reserve(customer, id, start, start);
        jdbc.update("UPDATE bookings SET status='CONFIRMED' WHERE booking_reference=?", reference);
        vehicles.delete(owner, id, id);
        assertEquals(BookingStatus.CONFIRMED, reservations.details(customer, reference).status());
        var form = new VehicleRequest("Tourer", VehicleType.BIKE, "MH" + id, 125, "Engine", "Tourer",
                new java.math.BigDecimal("800.00"));
        assertThrows(DuplicateRegistrationException.class, () -> vehicles.create(owner, id, form, List.of(TestPhotos.png())));
    }

    @Test
    void independentHoldsAndDeletion() {
        var owner = users.findById(id).orElseThrow();
        String first = reservations.reserve(customer, id, start, start);
        String second = reservations.reserve(customer, id, start.plusDays(1), start.plusDays(1));
        String other = reservations.reserve(customer, id + 1, start, start);
        vehicles.delete(owner, id, id);
        assertEquals(BookingStatus.CANCELLED, reservations.details(customer, first).status());
        assertEquals(BookingStatus.CANCELLED, reservations.details(customer, second).status());
        assertEquals(BookingStatus.PENDING_PAYMENT, reservations.details(customer, other).status());
        shops.delete(owner, id);
        assertEquals(BookingStatus.CANCELLED, reservations.details(customer, other).status());
        assertThrows(ResponseStatusException.class, () -> reservations.reserve(customer, id + 1, start, start));
    }
}
