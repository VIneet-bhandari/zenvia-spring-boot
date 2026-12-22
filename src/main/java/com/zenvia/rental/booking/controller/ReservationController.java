package com.zenvia.rental.booking.controller;

import com.zenvia.rental.booking.service.ReservationService;
import com.zenvia.rental.booking.enums.BookingStatus;
import com.zenvia.rental.payment.gateway.RazorpayGateway;
import com.zenvia.rental.payment.repository.PaymentRepository;
import com.zenvia.rental.user.service.CurrentAccount;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.transaction.TransactionTimedOutException;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import java.time.LocalDate;

@Controller
@RequestMapping("/customer/reservations")
public class ReservationController {
    private final CurrentAccount accounts;
    private final ReservationService reservations;

    private final PaymentRepository payments;
    private final RazorpayGateway gateway;

    public ReservationController(CurrentAccount accounts, ReservationService reservations,
                                 PaymentRepository payments, RazorpayGateway gateway) {
        this.payments = payments;
        this.gateway = gateway;
        this.accounts = accounts;
        this.reservations = reservations;
    }

    @PostMapping
    public String create(Authentication auth, @RequestParam Long vehicleId,
                         @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate start,
                         @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate end) {
        String reference = reservations.reserve(accounts.get(auth).getId(), vehicleId, start, end);
        return "redirect:/customer/reservations/" + reference;
    }

    @GetMapping
    public String list(Authentication auth, Model model, @RequestParam(defaultValue = "all") String view) {
        var history = reservations.mine(accounts.get(auth).getId());
        model.addAttribute("view", view);
        model.addAttribute("reservations", history.stream().filter(hold -> switch (view) {
            case "upcoming" -> hold.status() == BookingStatus.CONFIRMED;
            case "past" -> hold.status() == BookingStatus.COMPLETED;
            case "holds" -> hold.status() == BookingStatus.PENDING_PAYMENT;
            default -> true;
        }).toList());
        return "booking/list";
    }

    @GetMapping("/{reference}")
    public String details(Authentication auth, @PathVariable String reference, Model model) {
        var customer = accounts.get(auth).getId();
        model.addAttribute("hold", reservations.details(customer, reference));
        model.addAttribute("payments", payments.history(reference, customer));
        model.addAttribute("checkoutEnabled", gateway.enabled());
        return "booking/details";
    }

    @ExceptionHandler(ResponseStatusException.class)
    public String problem(ResponseStatusException failure, HttpServletResponse response, Model model) {
        response.setStatus(failure.getStatusCode().value());
        model.addAttribute("problem", failure.getReason());
        return "booking/problem";
    }

    @ExceptionHandler({PessimisticLockingFailureException.class, QueryTimeoutException.class, TransactionTimedOutException.class})
    public String busy(HttpServletResponse response, Model model) {
        response.setStatus(503);
        model.addAttribute("problem", "The vehicle is busy. Check availability and try again.");
        return "booking/problem";
    }
}
