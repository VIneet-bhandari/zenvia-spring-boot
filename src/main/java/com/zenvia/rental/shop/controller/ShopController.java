package com.zenvia.rental.shop.controller;

import com.zenvia.rental.shop.dto.ShopCreateRequest;
import com.zenvia.rental.storage.service.UploadException;
import org.springframework.web.multipart.MultipartFile;
import java.util.List;
import com.zenvia.rental.shop.enums.ShopApprovalStatus;
import com.zenvia.rental.shop.service.ShopService;
import com.zenvia.rental.user.service.CurrentAccount;
import jakarta.validation.Valid;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/owner/shop")
public class ShopController {
    private final CurrentAccount accounts;
    private final ShopService shops;

    public ShopController(CurrentAccount accounts, ShopService shops) {
        this.accounts = accounts;
        this.shops = shops;
    }

    @GetMapping
    public String show(Authentication auth, Model model) {
        var shop = shops.current(accounts.get(auth)).orElse(null);
        model.addAttribute("shop", shop);
        if (shop != null && shop.status() == ShopApprovalStatus.REJECTED) {
            model.addAttribute("editId", shop.id());
            model.addAttribute("revision", shop.revision());
            model.addAttribute("form", new ShopCreateRequest(shop.name(), shop.description(), shop.address(),
                    shop.city(), shop.state(), shop.postalCode(), shop.contactNumber()));
        } else if (shop == null) {
            model.addAttribute("form", new ShopCreateRequest("", "", "", "", "", "", ""));
        }
        return "owner/shop";
    }

    @PostMapping("/{id}/resubmit")
    public String resubmit(Authentication auth, @PathVariable Long id, @RequestParam int revision,
                           @Valid @ModelAttribute("form") ShopCreateRequest form, BindingResult errors,
                           Model model, RedirectAttributes redirect) {
        if (errors.hasErrors()) {
            model.addAttribute("editId", id);
            model.addAttribute("revision", revision);
            return "owner/shop";
        }
        boolean changed = shops.resubmit(accounts.get(auth), id, revision, form);
        redirect.addFlashAttribute("notice", changed ? "Corrections submitted for review." : "Shop already changed.");
        return "redirect:/owner/shop";
    }

    @PostMapping
    public String create(Authentication auth, @Valid @ModelAttribute("form") ShopCreateRequest form,
                         BindingResult errors, @RequestParam(required = false) List<MultipartFile> photos,
                         RedirectAttributes redirect) {
        if (errors.hasErrors()) return "owner/shop";
        boolean created;
        try {
            created = shops.create(accounts.get(auth), form, photos);
        } catch (UploadException failure) {
            errors.reject("photos", failure.getMessage());
            return "owner/shop";
        }
        redirect.addFlashAttribute("notice", created ? "Shop created and awaiting approval."
                : "You already have an active shop.");
        return "redirect:/owner/shop";
    }

    @PostMapping("/{id}/photos")
    public String photos(Authentication auth, @PathVariable Long id,
                         @RequestParam(required = false) List<MultipartFile> photos, RedirectAttributes redirect) {
        try {
            shops.addPhotos(accounts.get(auth), id, photos);
            redirect.addFlashAttribute("notice", "Shop photos saved.");
        } catch (UploadException failure) {
            redirect.addFlashAttribute("notice", failure.getMessage());
        }
        return "redirect:/owner/shop";
    }

    @PostMapping("/{id}/delete")
    public String delete(Authentication auth, @PathVariable Long id, RedirectAttributes redirect) {
        shops.delete(accounts.get(auth), id);
        redirect.addFlashAttribute("notice", "Shop removed. You can now create a new shop.");
        return "redirect:/owner/shop";
    }
}
