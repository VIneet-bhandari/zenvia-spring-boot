package com.zenvia.rental.auth.controller;

import com.zenvia.rental.auth.service.VerificationService;
import com.zenvia.rental.user.service.CurrentAccount;
import org.springframework.mail.MailException;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/verify")
public class VerificationController {
    private final CurrentAccount accounts;
    private final VerificationService verification;

    public VerificationController(CurrentAccount accounts, VerificationService verification) {
        this.accounts = accounts;
        this.verification = verification;
    }

    @GetMapping
    public String page(Authentication auth, Model model) {
        model.addAttribute("verified", accounts.get(auth).isEmailVerified());
        model.addAttribute("configured", verification.configured());
        return "auth/verify";
    }

    @PostMapping("/send")
    public String send(Authentication auth, RedirectAttributes redirect) {
        var user = accounts.get(auth);
        String code = verification.issue(user.getId());
        String notice = "Please wait a minute before requesting another code.";
        if (code != null) {
            try {
                verification.deliver(user.getEmail(), code);
                notice = "Check your email. The code expires in 15 minutes.";
            } catch (MailException failure) {
                notice = "Delivery failed. Please try again in a minute.";
            }
        }
        redirect.addFlashAttribute("notice", notice);
        return "redirect:/verify";
    }

    @PostMapping
    public String confirm(Authentication auth, @RequestParam String code, RedirectAttributes redirect) {
        if (!verification.confirm(accounts.get(auth).getId(), code)) {
            redirect.addFlashAttribute("notice", "Invalid or expired code.");
        }
        return "redirect:/verify";
    }
}
