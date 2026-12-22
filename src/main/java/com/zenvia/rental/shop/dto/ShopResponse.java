package com.zenvia.rental.shop.dto;

import com.zenvia.rental.shop.entity.Shop;
import com.zenvia.rental.shop.enums.ShopApprovalStatus;

public record ShopResponse(Long id, String name, String description, String address, String city,
                           String state, String postalCode, String contactNumber, ShopApprovalStatus status,
                           String rejectionReason, int revision, java.util.List<String> images) {
    public static ShopResponse from(Shop shop) {
        return new ShopResponse(shop.getId(), shop.getName(), shop.getDescription(), shop.getAddress(),
                shop.getCity(), shop.getState(), shop.getPostalCode(), shop.getContactNumber(),
                shop.getApprovalStatus(), shop.getRejectionReason(), shop.getRevision(), shop.getImages());
    }
}
