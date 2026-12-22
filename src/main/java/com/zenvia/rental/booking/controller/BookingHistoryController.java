package com.zenvia.rental.booking.controller;

import com.zenvia.rental.booking.service.BookingHistoryService;
import com.zenvia.rental.user.service.CurrentAccount;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import java.time.Clock;

@Controller
public class BookingHistoryController {
    private final BookingHistoryService history;
    private final CurrentAccount accounts;
    private final Clock clock;

    public BookingHistoryController(BookingHistoryService history, CurrentAccount accounts, Clock clock) {
        this.history = history;
        this.accounts = accounts;
        this.clock = clock;
    }

    @GetMapping("/owner/bookings")
    public String owner(Authentication auth, Model model) {
        model.addAttribute("bookings", history.forOwner(accounts.get(auth)));
        model.addAttribute("admin", false);
        model.addAttribute("now", clock.instant());
        return "booking/overview";
    }

    @GetMapping("/admin/bookings")
    public String admin(Authentication auth, Model model) {
        model.addAttribute("bookings", history.forAdmin(accounts.get(auth)));
        model.addAttribute("admin", true);
        model.addAttribute("now", clock.instant());
        return "booking/overview";
    }
}
