package com.zenvia.rental.vehicle.repository;

import com.zenvia.rental.vehicle.entity.Vehicle;
import com.zenvia.rental.shop.entity.Shop;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Lock;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import com.zenvia.rental.shop.enums.ShopApprovalStatus;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import java.util.List;
import java.util.Optional;

public interface VehicleRepository extends Repository<Vehicle, Long> {
    @Query("select v.shop.id from Vehicle v where v.id = :id")
    Optional<Long> shopIdFor(Long id);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Vehicle> findLockedById(Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Vehicle> findLockedByIdAndShop_IdAndDeletedAtIsNull(Long id, Long shopId);

    Vehicle saveAndFlush(Vehicle vehicle);
    @Modifying
    @Query("update Vehicle v set v.deletedAt = :now, v.updatedAt = :now where v.shop.id = :shopId and v.deletedAt is null")
    int retireAll(Long shopId, Instant now);
    boolean existsByRegistrationNumberAndDeletedAtIsNull(String registrationNumber);
    Optional<Vehicle> findByIdAndShop_IdAndDeletedAtIsNull(Long id, Long shopId);

    @EntityGraph(attributePaths = "images")
    List<Vehicle> findByShop_IdAndDeletedAtIsNull(Long shopId);

    @EntityGraph(attributePaths = "images")
    List<Vehicle> findByShop_IdAndShop_ApprovalStatusAndShop_DeletedAtIsNullAndDeletedAtIsNull(
            Long shopId, ShopApprovalStatus status);

    @EntityGraph(attributePaths = "images")
    Optional<Vehicle> findByIdAndShop_ApprovalStatusAndShop_DeletedAtIsNullAndDeletedAtIsNull(
            Long id, ShopApprovalStatus status);

    @Query("select v.shop from Vehicle v join v.images url where url = :url and v.deletedAt is null and v.shop.deletedAt is null")
    Optional<Shop> shopForImage(String url);
}
