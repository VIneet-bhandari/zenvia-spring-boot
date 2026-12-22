package com.zenvia.rental.vehicle.controller;

import com.zenvia.rental.storage.service.UploadException;
import com.zenvia.rental.user.service.CurrentAccount;
import com.zenvia.rental.vehicle.dto.VehicleRequest;
import com.zenvia.rental.vehicle.service.DuplicateRegistrationException;
import com.zenvia.rental.vehicle.service.VehicleService;
import com.zenvia.rental.shop.service.ShopService;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.List;

@Controller
public class VehicleController {
    private final VehicleService vehicles;
    private final CurrentAccount accounts;
    private final ShopService shops;

    public VehicleController(VehicleService vehicles, CurrentAccount accounts, ShopService shops) {
        this.vehicles = vehicles;
        this.accounts = accounts;
        this.shops = shops;
    }

    @GetMapping("/owner/vehicles")
    public String inventory(Authentication auth, Model model, @ModelAttribute("form") VehicleRequest form) {
        var owner = accounts.get(auth);
        var shop = shops.current(owner);
        if (shop.isEmpty()) return "redirect:/owner/shop";
        model.addAttribute("shopId", shop.get().id());
        model.addAttribute("vehicles", vehicles.inventory(owner));
        return "owner/vehicles";
    }

    @PostMapping("/owner/shop/{shopId}/vehicles")
    public String create(Authentication auth, @PathVariable Long shopId,
                         @Valid @ModelAttribute("form") VehicleRequest form, BindingResult errors,
                         @RequestParam(required = false) List<MultipartFile> photos,
                         Model model, RedirectAttributes redirect) {
        if (!errors.hasErrors()) {
            try {
                vehicles.create(accounts.get(auth), shopId, form, photos);
                redirect.addFlashAttribute("notice", "Vehicle added.");
                return "redirect:/owner/vehicles";
            } catch (UploadException failure) {
                errors.reject("photos", failure.getMessage());
            } catch (DuplicateRegistrationException failure) {
                errors.rejectValue("registrationNumber", "duplicate", failure.getMessage());
            }
        }
        return inventory(auth, model, form);
    }

    @PostMapping("/owner/shop/{shopId}/vehicles/{id}/delete")
    public String delete(Authentication auth, @PathVariable Long shopId, @PathVariable Long id,
                         RedirectAttributes redirect) {
        vehicles.delete(accounts.get(auth), shopId, id);
        redirect.addFlashAttribute("notice", "Vehicle removed.");
        return "redirect:/owner/vehicles";
    }

    @GetMapping("/vehicles/{id}")
    public String details(@PathVariable Long id, Model model, HttpServletResponse response, Authentication auth) {
        model.addAttribute("guest", auth == null);
        model.addAttribute("customer", auth != null && auth.getAuthorities().stream()
                .anyMatch(role -> "ROLE_CUSTOMER".equals(role.getAuthority())));
        var listing = vehicles.listing(id);
        if (listing.isEmpty()) {
            response.setStatus(404);
            return "error/404";
        }
        model.addAttribute("vehicle", listing.get());
        return "vehicle/details";
    }
}
