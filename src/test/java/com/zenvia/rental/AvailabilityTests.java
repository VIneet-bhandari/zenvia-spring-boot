package com.zenvia.rental;

import com.zenvia.rental.booking.repository.BookingRepository;
import com.zenvia.rental.booking.service.AvailabilityService;
import com.zenvia.rental.vehicle.service.VehicleService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.time.*;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@ActiveProfiles("test")
@AutoConfigureMockMvc
@Transactional
class AvailabilityTests {
    private static final Instant NOW = Instant.parse("2027-12-31T18:30:00Z");
    private static final ZoneId INDIA = ZoneId.of("Asia/Kolkata");
    private static final String URL = "/vehicles/8001";

    @TestConfiguration
    static class TestTime {
        @Bean @Primary
        Clock fixedClock() { return Clock.fixed(NOW, INDIA); }
    }

    @Autowired JdbcTemplate jdbc;
    @Autowired MockMvc mvc;
    @Autowired BookingRepository bookings;
    @Autowired VehicleService vehicles;

    @BeforeEach
    void inventory() {
        jdbc.update("""
            INSERT INTO users(id, full_name, email, password_hash, phone_number, account_role, created_at, updated_at)
            VALUES (8001,'Owner','availability-owner@example.org','hash','9876543210','SHOP_OWNER',now(),now()),
                   (8002,'Rider','availability-rider@example.org','hash',null,'CUSTOMER',now(),now())
            """);
        jdbc.update("""
            INSERT INTO shops(id,owner_id,name,description,address,city,state,postal_code,contact_number,
                              approval_status,created_at,updated_at)
            VALUES (8001,8001,'Wheels','Shop','Road','Pune','MH','411001','9876543210','APPROVED',now(),now())
            """);
        jdbc.update("""
            INSERT INTO vehicles(id,shop_id,name,vehicle_type,registration_number,engine_capacity_cc,engine_details,
                                 description,daily_price,created_at,updated_at)
            VALUES (8001,8001,'City','BIKE','MH12XY8001',125,'engine','city ride',799.95,now(),now()),
                   (8002,8001,'Town','BIKE','MH12XY8002',125,'engine','town ride',500,now(),now())
            """);
    }

    private void block(int vehicle, int day, int days, String status, Instant expires) {
        LocalDate start = LocalDate.of(2028, 1, day);
        jdbc.update("""
            INSERT INTO bookings(booking_reference,customer_id,vehicle_id,start_date,end_date,total_days,
                                 daily_price,total_amount,currency,status,expires_at,created_at,updated_at)
            VALUES (?,8002,?,?,?,?,500,?,'INR',?,?,now(),now())
            """, UUID.randomUUID().toString(), vehicle, start, start.plusDays(days - 1), days, 500 * days, status, expires);
    }

    @Test
    void indiaMidnightLeapYearAndYearRollover() throws Exception {
        mvc.perform(get(URL + "/availability")).andExpect(status().isOk())
                .andExpect(jsonPath("$.today").value("2028-01-01"))
                .andExpect(jsonPath("$.lastDate").value("2028-02-29"))
                .andExpect(jsonPath("$.maxDays").value(14));
        var december = new AvailabilityService(bookings, vehicles, Clock.fixed(NOW.minusSeconds(1), INDIA));
        assertEquals(LocalDate.of(2028, 1, 31), december.calendar(8001L).lastDate());
    }

    @Test
    void pricesAreInclusiveAndNeverTakenFromTheBrowser() throws Exception {
        mvc.perform(get(URL + "/quote?start=2028-01-01&end=2028-01-01&totalAmount=1&dailyPrice=1"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalDays").value(1))
                .andExpect(jsonPath("$.totalAmount").value(799.95));
        mvc.perform(get(URL + "/quote?start=2028-02-16&end=2028-02-29"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalDays").value(14))
                .andExpect(jsonPath("$.totalAmount").value(11199.30));
        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM bookings WHERE vehicle_id=8001", Integer.class));
    }

    @ParameterizedTest
    @CsvSource({"2027-12-31,2028-01-01", "2028-02-29,2028-03-01", "2028-01-01,2028-01-15",
            "2028-01-02,2028-01-01", "bad,2028-01-03"})
    void invalidDates(String start, String end) throws Exception {
        mvc.perform(get(URL + "/quote").param("start", start).param("end", end)).andExpect(status().isBadRequest());
    }

    @ParameterizedTest
    @CsvSource({"07,09,200", "07,10,409", "10,14,409", "11,12,409", "08,16,409", "14,16,409", "15,17,200"})
    void inclusiveOverlap(String first, String last, int expected) throws Exception {
        block(8001, 10, 5, "CONFIRMED", null);
        mvc.perform(get(URL + "/quote").param("start", "2028-01-" + first).param("end", "2028-01-" + last))
                .andExpect(status().is(expected));
    }

    @Test
    void onlyConfirmedAndLiveHoldsForThisVehicleBlockDates() throws Exception {
        block(8001, 1, 2, "CONFIRMED", null);
        block(8001, 3, 1, "PENDING_PAYMENT", NOW.plusSeconds(1));
        block(8001, 4, 1, "PENDING_PAYMENT", NOW);
        block(8001, 5, 1, "CANCELLED", null);
        block(8001, 6, 1, "EXPIRED", null);
        block(8002, 7, 1, "CONFIRMED", null);
        mvc.perform(get(URL + "/availability")).andExpect(status().isOk())
                .andExpect(jsonPath("$.unavailable.length()").value(3))
                .andExpect(jsonPath("$.unavailable[2]").value("2028-01-03"));
        mvc.perform(get(URL + "/quote?start=2028-01-03&end=2028-01-03")).andExpect(status().isConflict());
    }

    @Test
    void hiddenListingsCannotBeQuoted() throws Exception {
        jdbc.update("UPDATE shops SET approval_status='PENDING_APPROVAL' WHERE id=8001");
        mvc.perform(get(URL + "/availability")).andExpect(status().isNotFound());
        mvc.perform(get(URL + "/quote?start=2028-01-01&end=2028-01-01")).andExpect(status().isNotFound());
        jdbc.update("UPDATE shops SET approval_status='APPROVED' WHERE id=8001");
        jdbc.update("UPDATE vehicles SET deleted_at=now() WHERE id=8001");
        mvc.perform(get(URL + "/quote?start=2028-01-01&end=2028-01-01")).andExpect(status().isNotFound());
    }
}
