package com.zenvia.rental.user.controller;

import com.zenvia.rental.user.dto.ProfileRequest;
import com.zenvia.rental.user.service.*;
import jakarta.validation.Valid;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/customer/profile")
public class ProfileController {
    private final CurrentAccount accounts;
    private final ProfileService profiles;
    private final LicenceProtection protection;

    public ProfileController(CurrentAccount accounts, ProfileService profiles, LicenceProtection protection) {
        this.accounts = accounts;
        this.profiles = profiles;
        this.protection = protection;
    }

    @ModelAttribute("configured")
    boolean configured() { return protection.configured(); }

    @GetMapping
    public String show(Authentication auth, Model model) {
        var user = accounts.get(auth);
        var expiry = profiles.expiry(user);
        model.addAttribute("onFile", expiry != null);
        model.addAttribute("form", new ProfileRequest(user.getPhoneNumber(), null, expiry));
        return "customer/profile";
    }

    @PostMapping
    public String save(@Valid @ModelAttribute("form") ProfileRequest form, BindingResult errors,
                       Authentication auth, RedirectAttributes redirect) {
        if (form.expiry() != null && form.expiry().isBefore(profiles.today())) {
            errors.rejectValue("expiry", "expired", "Your licence has expired.");
        }
        if (!configured() || errors.hasErrors()) return "customer/profile";
        profiles.save(accounts.get(auth).getId(), form);
        redirect.addFlashAttribute("saved", true);
        return "redirect:/customer/profile";
    }
}
