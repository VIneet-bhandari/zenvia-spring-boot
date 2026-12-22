package com.zenvia.rental;

import com.zenvia.rental.shop.dto.ShopCreateRequest;
import com.zenvia.rental.shop.service.ShopService;
import com.zenvia.rental.user.entity.User;
import com.zenvia.rental.user.enums.Role;
import com.zenvia.rental.user.repository.UserRepository;
import com.zenvia.rental.vehicle.service.VehicleService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@ActiveProfiles("test")
@AutoConfigureMockMvc
class VehicleTests {
    @Autowired MockMvc mvc;
    @Autowired UserRepository users;
    @Autowired ShopService shops;
    @Autowired VehicleService vehicles;
    @Autowired JdbcTemplate jdbc;

    private User owner(String email) {
        var account = users.saveAndFlush(new User("Owner", email, "hash", "9876543210", Role.SHOP_OWNER));
        shops.create(account, new ShopCreateRequest("Hill Rentals", "Rental shop", "Park Road",
                "Pune", "Maharashtra", "411001", "9876543210"), List.of(TestPhotos.png()));
        return account;
    }

    private MockMultipartHttpServletRequestBuilder create(Long shop, String reg) {
        return multipart("/owner/shop/" + shop + "/vehicles").with(csrf())
                .param("name", "City Ride").param("type", "SCOOTY").param("registrationNumber", reg)
                .param("engineCapacityCc", "125").param("engineDetails", "Air cooled")
                .param("description", "Urban scooter").param("dailyPrice", "799.50");
    }

    @Test
    void publicPagesAndImagesFollowApprovalAndVehicleDeletion() throws Exception {
        var account = owner("vehicle-one@example.org");
        var principal = user(account.getEmail()).roles("SHOP_OWNER");
        var shop = shops.current(account).orElseThrow();
        mvc.perform(get("/owner/vehicles").with(principal)).andExpect(status().isOk());
        mvc.perform(create(shop.id(), "mh 12-ab 1234").file(TestPhotos.png()).file(TestPhotos.png()).with(principal))
                .andExpect(redirectedUrl("/owner/vehicles"));
        var ride = vehicles.inventory(account).getFirst();
        assertEquals("MH12AB1234", ride.registrationNumber());
        assertEquals(2, ride.images().size());
        String url = "/vehicles/" + ride.id();
        String photo = ride.images().getFirst();
        mvc.perform(get(url)).andExpect(status().isNotFound());
        mvc.perform(get(photo)).andExpect(status().isNotFound());
        mvc.perform(get(photo).with(principal)).andExpect(status().isOk());
        mvc.perform(get(shop.images().getFirst())).andExpect(status().isNotFound());
        mvc.perform(get("/owner/vehicles").with(principal)).andExpect(content().string(containsString("MH12AB1234")));
        jdbc.update("UPDATE shops SET approval_status='APPROVED' WHERE id=?", shop.id());
        mvc.perform(get("/shops/" + shop.id())).andExpect(content().string(containsString(url)));
        mvc.perform(get(url)).andExpect(content().string(containsString("799.50")));
        mvc.perform(get(photo)).andExpect(status().isOk()).andExpect(content().contentType("image/png"));
        mvc.perform(get(shop.images().getFirst())).andExpect(status().isOk());
        String delete = "/owner/shop/" + shop.id() + "/vehicles/" + ride.id() + "/delete";
        mvc.perform(post(delete).with(principal)).andExpect(status().isForbidden());
        mvc.perform(post(delete).with(principal).with(csrf())).andExpect(redirectedUrl("/owner/vehicles"));
        mvc.perform(get(url)).andExpect(status().isNotFound());
        mvc.perform(get(photo)).andExpect(status().isNotFound());
        assertNotNull(jdbc.queryForObject("SELECT deleted_at FROM vehicles WHERE id=?", Object.class, ride.id()));
    }

    @Test
    void ownershipUniquenessAndShopDeletion() throws Exception {
        var first = owner("vehicle-two@example.org");
        var second = owner("vehicle-three@example.org");
        var a = user(first.getEmail()).roles("SHOP_OWNER");
        var b = user(second.getEmail()).roles("SHOP_OWNER");
        Long shop = shops.current(first).orElseThrow().id();
        Long other = shops.current(second).orElseThrow().id();
        mvc.perform(create(shop, "MH12AB7777").file(TestPhotos.png()).with(b)).andExpect(status().isForbidden());
        mvc.perform(create(shop, "MH12AB7777").file(TestPhotos.png()).with(a)).andExpect(redirectedUrl("/owner/vehicles"));
        var ride = vehicles.inventory(first).getFirst();
        mvc.perform(create(other, "mh12-ab7777").file(TestPhotos.png()).with(b))
                .andExpect(model().attributeHasFieldErrors("form", "registrationNumber"));
        mvc.perform(post("/owner/shop/" + other + "/vehicles/" + ride.id() + "/delete").with(b).with(csrf()))
                .andExpect(status().isForbidden());
        jdbc.update("UPDATE shops SET approval_status='APPROVED' WHERE id=?", shop);
        assertTrue(vehicles.listing(ride.id()).isPresent());
        shops.delete(first, shop);
        assertTrue(vehicles.listing(ride.id()).isEmpty());
        mvc.perform(get(ride.images().getFirst())).andExpect(status().isNotFound());
        assertNotNull(jdbc.queryForObject("SELECT deleted_at FROM vehicles WHERE id=?", Object.class, ride.id()));
    }

    @Test
    void existingShopCanAddPhotosAndListABike() throws Exception {
        var account = owner("vehicle-five@example.org");
        var principal = user(account.getEmail()).roles("SHOP_OWNER");
        Long shopId = shops.current(account).orElseThrow().id();
        // Shops created before V6 have no image rows.
        jdbc.update("DELETE FROM shop_images WHERE shop_id = ?", shopId);
        String path = "/owner/shop/" + shopId;
        mvc.perform(multipart(path + "/photos").file(TestPhotos.png()).with(principal).with(csrf()))
                .andExpect(redirectedUrl("/owner/shop"));
        String photo = shops.current(account).orElseThrow().images().getFirst();
        mvc.perform(get("/owner/shop").with(principal)).andExpect(content().string(containsString(photo)));
        mvc.perform(multipart(path + "/vehicles").file(TestPhotos.png()).with(principal).with(csrf())
                        .param("name", "Hill Bike").param("type", "BIKE").param("registrationNumber", "MH12AB8877")
                        .param("engineCapacityCc", "350").param("engineDetails", "Single cylinder")
                        .param("description", "Touring bike").param("dailyPrice", "1250"))
                .andExpect(redirectedUrl("/owner/vehicles"));
        var bike = vehicles.inventory(account).getFirst();
        assertEquals("BIKE", bike.type().name());
        jdbc.update("UPDATE shops SET approval_status='APPROVED' WHERE id=?", shopId);
        mvc.perform(get("/")).andExpect(content().string(containsString(photo)));
        shops.delete(account, shopId);
        mvc.perform(get(photo)).andExpect(status().isNotFound());
    }

    @Test
    void invalidFieldsAndBadUploadsDoNotPersist() throws Exception {
        var account = owner("vehicle-four@example.org");
        var principal = user(account.getEmail()).roles("SHOP_OWNER");
        Long id = shops.current(account).orElseThrow().id();
        mvc.perform(multipart("/owner/shop/" + id + "/vehicles").with(principal).with(csrf())
                        .param("dailyPrice", "-1").param("engineCapacityCc", "0").param("registrationNumber", "bad"))
                .andExpect(model().attributeHasFieldErrors("form", "dailyPrice", "engineCapacityCc", "registrationNumber"));
        long before = fileCount();
        var fake = new MockMultipartFile("photos", "fake.png", "image/png", "text".getBytes());
        mvc.perform(create(id, "MH12AB4321").file(TestPhotos.png()).file(fake).with(principal))
                .andExpect(model().attributeHasErrors("form"));
        mvc.perform(create(id, "MH12AB4321").with(principal)).andExpect(model().attributeHasErrors("form"));
        var many = create(id, "MH12AB4321");
        for (int i = 0; i < 6; i++) many.file(TestPhotos.png());
        mvc.perform(many.with(principal)).andExpect(model().attributeHasErrors("form"));
        var large = new MockMultipartFile("photos", new byte[5 * 1024 * 1024 + 1]);
        mvc.perform(create(id, "MH12AB4321").file(large).with(principal)).andExpect(model().attributeHasErrors("form"));
        assertTrue(vehicles.inventory(account).isEmpty());
        assertEquals(before, fileCount());
    }

    private long fileCount() throws Exception {
        try (var files = Files.list(Path.of("target/test-uploads"))) {
            return files.count();
        }
    }
}
