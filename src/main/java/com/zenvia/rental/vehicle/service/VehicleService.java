package com.zenvia.rental.vehicle.service;

import com.zenvia.rental.shop.enums.ShopApprovalStatus;
import com.zenvia.rental.shop.service.ShopService;
import com.zenvia.rental.booking.repository.BookingRepository;
import java.time.Clock;
import com.zenvia.rental.storage.service.ImageStorage;
import com.zenvia.rental.user.entity.User;
import com.zenvia.rental.vehicle.dto.VehicleRequest;
import com.zenvia.rental.vehicle.dto.VehicleResponse;
import com.zenvia.rental.vehicle.entity.Vehicle;
import com.zenvia.rental.vehicle.repository.VehicleRepository;
import jakarta.validation.Valid;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.multipart.MultipartFile;
import java.util.List;
import java.util.Optional;

@Service
@Validated
public class VehicleService {
    private final ShopService shops;
    private final VehicleRepository vehicles;
    private final ImageStorage images;

    private final BookingRepository bookings;
    private final Clock clock;

    public VehicleService(ShopService shops, VehicleRepository vehicles, ImageStorage images,
                          BookingRepository bookings, Clock clock) {
        this.bookings = bookings;
        this.clock = clock;
        this.shops = shops;
        this.vehicles = vehicles;
        this.images = images;
    }

    @Transactional
    public void create(User owner, Long shopId, @Valid VehicleRequest form, List<MultipartFile> photos) {
        var shop = shops.lockOwnedShop(owner, shopId);
        if (vehicles.existsByRegistrationNumberAndDeletedAtIsNull(form.registrationNumber()) ||
                bookings.countOutstandingRentals(form.registrationNumber(), java.time.LocalDate.now(clock)) > 0) {
            throw new DuplicateRegistrationException();
        }
        var vehicle = new Vehicle(shop, form.name().strip(), form.type(), form.registrationNumber(),
                form.engineCapacityCc(), form.engineDetails().strip(), form.description().strip(),
                form.dailyPrice(), images.save(photos));
        try {
            vehicles.saveAndFlush(vehicle);
        } catch (DataIntegrityViolationException failure) {
            // A different shop may have registered the same vehicle after our initial check.
            if (String.valueOf(failure.getMostSpecificCause().getMessage()).toLowerCase(java.util.Locale.ROOT)
                    .contains("uk_active_registration")) throw new DuplicateRegistrationException();
            throw failure;
        }
    }

    @Transactional
    public void delete(User owner, Long shopId, Long id) {
        shops.lockOwnedShop(owner, shopId);
        vehicles.findLockedByIdAndShop_IdAndDeletedAtIsNull(id, shopId)
                .orElseThrow(() -> new AccessDeniedException("Vehicle unavailable")).softDelete();
        bookings.cancelHolds(shopId, id, clock.instant());
    }

    public List<VehicleResponse> inventory(User owner) {
        return shops.current(owner).map(shop -> vehicles.findByShop_IdAndDeletedAtIsNull(shop.id())
                .stream().map(VehicleResponse::from).toList()).orElse(List.of());
    }

    public List<VehicleResponse> listings(Long shopId) {
        return vehicles.findByShop_IdAndShop_ApprovalStatusAndShop_DeletedAtIsNullAndDeletedAtIsNull(
                shopId, ShopApprovalStatus.APPROVED).stream().map(VehicleResponse::from).toList();
    }

    public Optional<VehicleResponse> listing(Long id) {
        return vehicles.findByIdAndShop_ApprovalStatusAndShop_DeletedAtIsNullAndDeletedAtIsNull(
                id, ShopApprovalStatus.APPROVED).map(VehicleResponse::from);
    }
}
