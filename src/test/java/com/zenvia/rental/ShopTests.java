package com.zenvia.rental;

import com.zenvia.rental.shop.dto.ShopCreateRequest;
import com.zenvia.rental.shop.enums.ShopApprovalStatus;
import com.zenvia.rental.shop.repository.ShopRepository;
import com.zenvia.rental.shop.service.ShopService;
import com.zenvia.rental.user.entity.User;
import com.zenvia.rental.user.enums.Role;
import com.zenvia.rental.user.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder;

import java.util.concurrent.*;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@ActiveProfiles("test")
@AutoConfigureMockMvc
class ShopTests {
    @Autowired MockMvc mvc;
    @Autowired UserRepository users;
    @Autowired ShopService service;
    @Autowired ShopRepository shops;
    @Autowired JdbcTemplate jdbc;

    private final ShopCreateRequest form = new ShopCreateRequest("City Wheels", "Local rentals",
            "1 Park Road", "Pune", "Maharashtra", "411001", "9876543210");

    private User owner(String name) {
        return users.saveAndFlush(new User(name, name + "@example.org", "hash", "9876543210", Role.SHOP_OWNER));
    }

    private MockMultipartHttpServletRequestBuilder create() {
        return multipart("/owner/shop").file(TestPhotos.png()).with(csrf()).param("name", form.name()).param("description", form.description())
                .param("address", form.address()).param("city", form.city()).param("state", form.state())
                .param("postalCode", form.postalCode()).param("contactNumber", form.contactNumber());
    }

    @Test
    void createsOnlyPendingShopForAuthenticatedOwner() throws Exception {
        User account = owner("wheels");
        var principal = user(account.getEmail()).roles("SHOP_OWNER");
        mvc.perform(get("/owner/shop").with(principal)).andExpect(status().isOk())
                .andExpect(content().string(containsString("Create your shop")));
        mvc.perform(create().with(principal).param("ownerId", "-1").param("approvalStatus", "APPROVED"))
                .andExpect(redirectedUrl("/owner/shop"));
        var shop = service.current(account).orElseThrow();
        assertEquals(ShopApprovalStatus.PENDING_APPROVAL, shop.status());
        mvc.perform(get("/owner/shop").with(principal)).andExpect(status().isOk())
                .andExpect(content().string(containsString("Pending approval")));
        mvc.perform(create().with(principal)).andExpect(flash().attribute("notice", "You already have an active shop."));
        assertEquals(shop.id(), service.current(account).orElseThrow().id());
    }

    @Test
    void blocksUnauthorizedAndInvalidSubmissions() throws Exception {
        mvc.perform(create().with(user("rider").roles("CUSTOMER"))).andExpect(status().isForbidden());
        var principal = user("example").roles("SHOP_OWNER");
        mvc.perform(post("/owner/shop").with(principal)).andExpect(status().isForbidden());
        mvc.perform(post("/owner/shop").with(principal).with(csrf()).param("name", "   ")
                        .param("contactNumber", "abc").param("postalCode", "123"))
                .andExpect(model().attributeHasFieldErrors("form", "name", "contactNumber", "postalCode"));
    }

    @Test
    void deletionPreservesHistoryAndProtectsReplacement() throws Exception {
        User first = owner("first-shop");
        User second = owner("second-shop");
        service.create(first, form, java.util.List.of(TestPhotos.png()));
        service.create(second, form, java.util.List.of(TestPhotos.png()));
        Long id = service.current(first).orElseThrow().id();
        jdbc.update("UPDATE shops SET approval_status='APPROVED' WHERE id=?", id);
        assertTrue(shops.findByApprovalStatusAndDeletedAtIsNull(ShopApprovalStatus.APPROVED)
                .stream().anyMatch(shop -> shop.getId().equals(id)));
        String url = "/owner/shop/" + id + "/delete";
        mvc.perform(post(url).with(csrf()).with(user(second.getEmail()).roles("SHOP_OWNER")))
                .andExpect(status().isForbidden());
        var principal = user(first.getEmail()).roles("SHOP_OWNER");
        mvc.perform(post(url).with(principal)).andExpect(status().isForbidden());
        mvc.perform(post(url).with(principal).with(csrf())).andExpect(redirectedUrl("/owner/shop"));
        assertTrue(service.current(first).isEmpty());
        assertNotNull(jdbc.queryForObject("SELECT deleted_at FROM shops WHERE id=?", Object.class, id));
        assertTrue(shops.findByApprovalStatusAndDeletedAtIsNull(ShopApprovalStatus.APPROVED)
                .stream().noneMatch(shop -> shop.getId().equals(id)));
        assertTrue(service.create(first, form, java.util.List.of(TestPhotos.png())));
        mvc.perform(post(url).with(principal).with(csrf())).andExpect(status().isForbidden());
        assertNotEquals(id, service.current(first).orElseThrow().id());
    }

    @Test
    void reviewControlsPublicVisibilityAndStaleDecisions() throws Exception {
        User account = owner("review-owner");
        User reviewer = users.saveAndFlush(new User("Reviewer", "review-admin@example.org", "hash", null, Role.ADMIN));
        var admin = user(reviewer.getEmail()).roles("ADMIN");
        var owner = user(account.getEmail()).roles("SHOP_OWNER");
        service.create(account, form, java.util.List.of(TestPhotos.png()));
        Long id = service.current(account).orElseThrow().id();
        String details = "/admin/shops/" + id;
        String review = details + "/review";
        String listing = "/shops/" + id;
        mvc.perform(get(listing)).andExpect(status().isNotFound());
        mvc.perform(get("/admin/shops").with(admin)).andExpect(content().string(containsString(details)));
        mvc.perform(get(details).with(admin)).andExpect(content().string(containsString("Approve and publish")));
        mvc.perform(post(review).with(admin).with(csrf()).param("revision", "0")
                .param("decision", "REJECTED").param("reason", "  ")).andExpect(redirectedUrl(details));
        mvc.perform(post(review).with(admin).with(csrf()).param("revision", "0")
                .param("decision", "REJECTED").param("reason", "Correct street name"))
                .andExpect(redirectedUrl("/admin/shops"));
        mvc.perform(get("/admin/shops?status=REJECTED").with(admin))
                .andExpect(content().string(containsString(details)));
        mvc.perform(get(listing)).andExpect(status().isNotFound());
        mvc.perform(get("/owner/shop").with(owner)).andExpect(content().string(containsString("Correct street name")));
        mvc.perform(post("/owner/shop/" + id + "/resubmit").with(owner).with(csrf())
                .param("revision", "1").param("name", "Updated Wheels").param("description", "Rental shop")
                .param("address", "42 Garden Street").param("city", "Pune").param("state", "Maharashtra")
                .param("postalCode", "411001").param("contactNumber", "9876543210"))
                .andExpect(redirectedUrl("/owner/shop"));
        mvc.perform(post(review).with(admin).with(csrf()).param("revision", "0").param("decision", "APPROVED"))
                .andExpect(redirectedUrl("/admin/shops"));
        mvc.perform(get("/")).andExpect(content().string(not(containsString("Updated Wheels"))));
        mvc.perform(post(review).with(admin).with(csrf()).param("revision", "2").param("decision", "APPROVED"))
                .andExpect(redirectedUrl("/admin/shops"));
        assertEquals(reviewer.getId(), jdbc.queryForObject("SELECT reviewed_by FROM shops WHERE id=?", Long.class, id));
        mvc.perform(get("/")).andExpect(content().string(containsString("Updated Wheels")));
        mvc.perform(get(listing)).andExpect(status().isOk()).andExpect(content().string(containsString("42 Garden Street")))
                .andExpect(content().string(not(containsString("Approve and publish"))));
        service.delete(account, id);
        mvc.perform(get("/")).andExpect(content().string(not(containsString("Updated Wheels"))));
        mvc.perform(get(listing)).andExpect(status().isNotFound());
    }

    @Test
    void onlyAdminsCanDecideAndDeletedShopsStayDeleted() throws Exception {
        User account = owner("private-shop");
        User reviewer = users.saveAndFlush(new User("Admin", "test-reviewer@example.org", "hash", null, Role.ADMIN));
        var admin = user(reviewer.getEmail()).roles("ADMIN");
        service.create(account, form, java.util.List.of(TestPhotos.png()));
        Long id = service.current(account).orElseThrow().id();
        String review = "/admin/shops/" + id + "/review";
        for (String role : new String[]{"SHOP_OWNER", "CUSTOMER"}) {
            mvc.perform(post(review).with(csrf()).with(user(account.getEmail()).roles(role))
                    .param("revision", "0").param("decision", "APPROVED")).andExpect(status().isForbidden());
        }
        mvc.perform(post(review).with(admin)).andExpect(status().isForbidden());
        service.delete(account, id);
        mvc.perform(post(review).with(admin).with(csrf()).param("revision", "1").param("decision", "APPROVED"))
                .andExpect(redirectedUrl("/admin/shops"));
        assertEquals("PENDING_APPROVAL", jdbc.queryForObject("SELECT approval_status FROM shops WHERE id=?", String.class, id));
    }

    @Test
    void concurrentCreatesAllowOnlyOneShop() throws Exception {
        User account = owner("race-shop");
        var start = new CyclicBarrier(2);
        Callable<Boolean> attempt = () -> {
            start.await(5, TimeUnit.SECONDS);
            return service.create(account, form, java.util.List.of(TestPhotos.png()));
        };
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(attempt);
            var second = executor.submit(attempt);
            assertNotEquals(first.get(10, TimeUnit.SECONDS), second.get(10, TimeUnit.SECONDS));
        }
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update("""
                INSERT INTO shops (owner_id,name,description,address,city,state,postal_code,contact_number,created_at,updated_at)
                SELECT owner_id,name,description,address,city,state,postal_code,contact_number,created_at,updated_at
                FROM shops WHERE owner_id=?
                """, account.getId()));
    }
}
