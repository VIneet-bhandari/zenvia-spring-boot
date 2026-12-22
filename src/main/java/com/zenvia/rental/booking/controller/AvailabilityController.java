package com.zenvia.rental.booking.controller;

import com.zenvia.rental.booking.service.AvailabilityService;
import com.zenvia.rental.vehicle.service.VehicleService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import java.time.LocalDate;

@RestController
@RequestMapping("/vehicles/{id}")
public class AvailabilityController {
    private final AvailabilityService service;
    private final VehicleService vehicles;

    public AvailabilityController(AvailabilityService service, VehicleService vehicles) {
        this.service = service;
        this.vehicles = vehicles;
    }

    @GetMapping("/availability")
    public ResponseEntity<?> calendar(@PathVariable Long id) {
        if (vehicles.listing(id).isEmpty()) return ResponseEntity.notFound().build();
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.calendar(id));
    }

    @GetMapping("/quote")
    public ResponseEntity<?> quote(@PathVariable Long id,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate start,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate end) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.quote(id, start, end));
    }
}
