package com.zenvia.rental.payment.controller;

import com.zenvia.rental.payment.dto.Checkout;
import com.zenvia.rental.payment.repository.PaymentRepository;
import com.zenvia.rental.payment.service.PaymentService;
import com.zenvia.rental.user.service.CurrentAccount;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

@Controller
public class PaymentController {
    private final CurrentAccount accounts;
    private final PaymentService service;
    private final PaymentRepository payments;

    public PaymentController(CurrentAccount accounts, PaymentService service, PaymentRepository payments) {
        this.accounts = accounts;
        this.service = service;
        this.payments = payments;
    }

    @PostMapping("/customer/payments/{reference}/order")
    @ResponseBody
    public Checkout order(@PathVariable String reference, Authentication auth) {
        return service.checkout(reference, accounts.get(auth).getId());
    }

    @PostMapping("/customer/payments/{reference}/verify")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void verify(@PathVariable String reference, Authentication auth,
                       @RequestParam String paymentId, @RequestParam String signature) {
        service.verify(reference, accounts.get(auth).getId(), paymentId, signature);
    }

    @PostMapping("/customer/payments/{reference}/refresh")
    public String refresh(@PathVariable String reference, Authentication auth) {
        service.refresh(reference, accounts.get(auth).getId());
        return "redirect:/customer/reservations/" + reference;
    }

    @PostMapping(value = "/webhooks/razorpay", consumes = "application/json")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void webhook(@RequestHeader("X-Razorpay-Signature") String signature, @RequestBody byte[] raw) {
        service.webhook(raw, signature);
    }

    @GetMapping("/admin/payments")
    public String exceptions(Model model) {
        model.addAttribute("payments", payments.exceptions());
        return "admin/payments";
    }

    @PostMapping("/admin/payments/{paymentId}/refresh")
    public String reconcile(@PathVariable String paymentId) {
        service.reconcile(paymentId);
        return "redirect:/admin/payments";
    }
}
