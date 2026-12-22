package com.zenvia.rental.auth.controller;

import com.zenvia.rental.auth.dto.RegistrationRequest;
import com.zenvia.rental.auth.service.DuplicateEmailException;
import com.zenvia.rental.auth.service.RegistrationService;
import jakarta.validation.Valid;
import org.springframework.stereotype.Controller;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.nio.charset.StandardCharsets;
import java.util.Objects;

@Controller
@RequestMapping("/register/{kind:customer|owner}")
public class RegistrationController {
    private final RegistrationService registrations;

    public RegistrationController(RegistrationService registrations) {
        this.registrations = registrations;
    }

    @ModelAttribute("owner")
    boolean isOwner(@PathVariable String kind) {
        return kind.equals("owner");
    }

    @GetMapping
    public String show(@ModelAttribute("form") RegistrationRequest form) {
        return "auth/register";
    }

    @PostMapping
    public String submit(@Valid @ModelAttribute("form") RegistrationRequest form,
                         BindingResult errors, @PathVariable String kind, RedirectAttributes redirect) {
        boolean owner = isOwner(kind);
        if (owner && (form.phoneNumber() == null || !form.phoneNumber().matches("[+]?[0-9]{10,15}"))) {
            errors.rejectValue("phoneNumber", "invalid", "Enter 10 to 15 digits, optionally starting with +.");
        }
        if (!Objects.equals(form.password(), form.confirmPassword())) {
            errors.rejectValue("confirmPassword", "mismatch", "Passwords must match.");
        }
        if (form.password() != null && form.password().getBytes(StandardCharsets.UTF_8).length > 72) {
            errors.rejectValue("password", "tooLong", "Password exceeds the 72-byte limit.");
        }
        if (errors.hasErrors()) return "auth/register";

        try {
            registrations.register(form, owner);
        } catch (DuplicateEmailException exception) {
            errors.rejectValue("email", "duplicate", exception.getMessage());
            return "auth/register";
        }
        redirect.addFlashAttribute("registered", true);
        return "redirect:/";
    }
}
