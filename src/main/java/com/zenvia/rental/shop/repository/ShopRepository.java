package com.zenvia.rental.shop.repository;

import com.zenvia.rental.shop.entity.Shop;
import com.zenvia.rental.shop.enums.ShopApprovalStatus;
import org.springframework.data.repository.Repository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.EntityGraph;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;

public interface ShopRepository extends Repository<Shop, Long> {
    Shop save(Shop shop);
    @Lock(LockModeType.PESSIMISTIC_READ)
    Optional<Shop> findSharedByIdAndApprovalStatusAndDeletedAtIsNull(Long id, ShopApprovalStatus status);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Shop> findLockedByIdAndDeletedAtIsNull(Long id);
    Optional<Shop> findByIdAndDeletedAtIsNull(Long id);
    Optional<Shop> findByIdAndApprovalStatusAndDeletedAtIsNull(Long id, ShopApprovalStatus status);
    Optional<Shop> findByOwnerIdAndDeletedAtIsNull(Long ownerId);
    @EntityGraph(attributePaths = "images")
    List<Shop> findByApprovalStatusAndDeletedAtIsNull(ShopApprovalStatus status);
    @Query("select s from Shop s join s.images url where url = :url and s.deletedAt is null")
    Optional<Shop> shopForImage(String url);
}
