package com.zenvia.rental.auth.controller;

import com.zenvia.rental.user.enums.Role;
import org.springframework.core.env.Environment;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class SessionController {
    private final Environment environment;

    public SessionController(Environment environment) {
        this.environment = environment;
    }

    @GetMapping("/login")
    public String login(Model model) {
        model.addAttribute("googleEnabled", environment.matchesProfiles("google"));
        return "auth/login";
    }

    @GetMapping("/dashboard")
    public String dashboard(Authentication authentication) {
        // Each account has exactly one application role.
        String authority = authentication.getAuthorities().stream()
                .map(granted -> granted.getAuthority())
                .filter(name -> name.startsWith("ROLE_"))
                .findFirst().orElseThrow();
        return switch (Role.valueOf(authority.substring("ROLE_".length()))) {
            case CUSTOMER -> "redirect:/customer/dashboard";
            case SHOP_OWNER -> "redirect:/owner/dashboard";
            case ADMIN -> "redirect:/admin/dashboard";
        };
    }

    @GetMapping("/customer/dashboard")
    public String customer(Model model) {
        model.addAttribute("customer", true);
        model.addAttribute("verify", true);
        model.addAttribute("title", "Customer dashboard");
        return "dashboard";
    }

    @GetMapping("/owner/dashboard")
    public String owner(Model model) {
        model.addAttribute("owner", true);
        model.addAttribute("verify", true);
        model.addAttribute("title", "Shop owner dashboard");
        return "dashboard";
    }

    @GetMapping("/admin/dashboard")
    public String admin(Model model) {
        model.addAttribute("admin", true);
        model.addAttribute("title", "Administrator dashboard");
        return "dashboard";
    }
}
