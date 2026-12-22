package com.zenvia.rental.admin.service;

import com.zenvia.rental.shop.dto.ShopResponse;
import com.zenvia.rental.shop.entity.Shop;
import com.zenvia.rental.shop.enums.ShopApprovalStatus;
import com.zenvia.rental.shop.repository.ShopRepository;
import com.zenvia.rental.user.entity.User;
import com.zenvia.rental.user.enums.Role;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

@Service
public class ShopReviewService {
    private final ShopRepository shops;

    public ShopReviewService(ShopRepository shops) {
        this.shops = shops;
    }

    private void requireAdmin(User admin) {
        if (!admin.isEnabled() || admin.getRole() != Role.ADMIN) {
            throw new AccessDeniedException("Administrator access required");
        }
    }

    public List<ShopResponse> queue(User admin, ShopApprovalStatus status) {
        requireAdmin(admin);
        return shops.findByApprovalStatusAndDeletedAtIsNull(status).stream().map(ShopResponse::from).toList();
    }

    public Optional<ShopResponse> details(User admin, Long id) {
        requireAdmin(admin);
        return shops.findByIdAndDeletedAtIsNull(id).map(ShopResponse::from);
    }

    @Transactional
    public boolean decide(User admin, Long id, int revision, ShopApprovalStatus decision, String reason) {
        requireAdmin(admin);
        if (decision == ShopApprovalStatus.PENDING_APPROVAL) return false;
        if (decision == ShopApprovalStatus.REJECTED &&
                (reason == null || reason.isBlank() || reason.length() > 500)) return false;

        Shop shop = shops.findLockedByIdAndDeletedAtIsNull(id).orElse(null);
        if (shop == null || shop.getRevision() != revision ||
                shop.getApprovalStatus() != ShopApprovalStatus.PENDING_APPROVAL) return false;
        shop.review(admin, decision == ShopApprovalStatus.APPROVED ? null : reason.strip());
        return true;
    }
}
