package com.zenvia.rental.booking.dto;

import java.time.LocalDate;
import java.util.List;

public record Availability(LocalDate today, LocalDate lastDate, int maxDays, List<LocalDate> unavailable) {}
