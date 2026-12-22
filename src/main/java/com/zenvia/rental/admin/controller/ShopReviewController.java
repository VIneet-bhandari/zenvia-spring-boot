package com.zenvia.rental.admin.controller;

import com.zenvia.rental.admin.service.ShopReviewService;
import com.zenvia.rental.shop.enums.ShopApprovalStatus;
import com.zenvia.rental.user.service.CurrentAccount;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/admin/shops")
public class ShopReviewController {
    private final ShopReviewService reviews;
    private final CurrentAccount accounts;

    public ShopReviewController(ShopReviewService reviews, CurrentAccount accounts) {
        this.reviews = reviews;
        this.accounts = accounts;
    }

    @GetMapping
    public String queue(Authentication auth, @RequestParam(defaultValue = "PENDING_APPROVAL") ShopApprovalStatus status,
                        Model model) {
        model.addAttribute("shops", reviews.queue(accounts.get(auth), status));
        model.addAttribute("status", status);
        return "admin/shops";
    }

    @GetMapping("/{id}")
    public String details(Authentication auth, @PathVariable Long id, Model model) {
        var shop = reviews.details(accounts.get(auth), id);
        if (shop.isEmpty()) return "redirect:/admin/shops";
        model.addAttribute("shop", shop.get());
        model.addAttribute("review", true);
        return "shop/details";
    }

    @PostMapping("/{id}/review")
    public String decide(Authentication auth, @PathVariable Long id, @RequestParam int revision,
                         @RequestParam ShopApprovalStatus decision, @RequestParam(defaultValue = "") String reason,
                         RedirectAttributes redirect) {
        if (decision == ShopApprovalStatus.REJECTED && (reason.isBlank() || reason.length() > 500)) {
            redirect.addFlashAttribute("notice", "Enter a rejection reason of 1 to 500 characters.");
            return "redirect:/admin/shops/" + id;
        }
        boolean saved = reviews.decide(accounts.get(auth), id, revision, decision, reason);
        redirect.addFlashAttribute("notice", saved ? "Review saved." : "Review not saved. Check the current listing.");
        return "redirect:/admin/shops";
    }
}
