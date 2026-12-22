package com.zenvia.rental.home.controller;

import org.springframework.stereotype.Controller;
import com.zenvia.rental.shop.service.ShopService;
import com.zenvia.rental.vehicle.service.VehicleService;
import org.springframework.web.bind.annotation.PathVariable;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class HomeController {
    private final ShopService shops;

    private final VehicleService vehicles;

    public HomeController(ShopService shops, VehicleService vehicles) {
        this.shops = shops;
        this.vehicles = vehicles;
    }

    @GetMapping("/shops/{id}")
    public String details(@PathVariable Long id, Model model, HttpServletResponse response) {
        var listing = shops.listing(id);
        if (listing.isEmpty()) {
            response.setStatus(404);
            return "error/404";
        }
        model.addAttribute("shop", listing.get());
        model.addAttribute("vehicles", vehicles.listings(id));
        return "shop/details";
    }

    @GetMapping("/")
    public String home(Model model, java.security.Principal principal) {
        model.addAttribute("signedIn", principal != null);
        model.addAttribute("brand", "Zenvia");
        model.addAttribute("shops", shops.listings());
        return "home";
    }
}
