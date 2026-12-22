package com.zenvia.rental.vehicle.dto;

import com.zenvia.rental.vehicle.entity.Vehicle;
import com.zenvia.rental.vehicle.enums.VehicleType;
import java.math.BigDecimal;
import java.util.List;

public record VehicleResponse(Long id, Long shopId, String name, VehicleType type, String registrationNumber,
                              Integer engineCapacityCc, String engineDetails, String description,
                              BigDecimal dailyPrice, List<String> images) {
    public static VehicleResponse from(Vehicle vehicle) {
        return new VehicleResponse(vehicle.getId(), vehicle.getShopId(), vehicle.getName(), vehicle.getType(),
                vehicle.getRegistrationNumber(), vehicle.getEngineCapacityCc(), vehicle.getEngineDetails(),
                vehicle.getDescription(), vehicle.getDailyPrice(), vehicle.getImages());
    }
}
