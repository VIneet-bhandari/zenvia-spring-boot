package com.zenvia.rental.shop.service;

import com.zenvia.rental.shop.dto.ShopCreateRequest;
import com.zenvia.rental.shop.dto.ShopResponse;
import com.zenvia.rental.shop.entity.Shop;
import com.zenvia.rental.shop.repository.ShopRepository;
import com.zenvia.rental.user.entity.User;
import com.zenvia.rental.user.enums.Role;
import com.zenvia.rental.user.repository.UserRepository;
import jakarta.validation.Valid;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;
import java.util.Optional;
import java.util.List;
import com.zenvia.rental.shop.enums.ShopApprovalStatus;
import com.zenvia.rental.storage.service.ImageStorage;
import com.zenvia.rental.storage.service.UploadException;
import com.zenvia.rental.vehicle.repository.VehicleRepository;
import com.zenvia.rental.booking.repository.BookingRepository;
import java.time.Clock;
import org.springframework.web.multipart.MultipartFile;

@Service
@Validated
public class ShopService {
    private final ShopRepository shops;
    private final UserRepository users;

    private final ImageStorage images;
    private final VehicleRepository vehicles;

    private final BookingRepository bookings;
    private final Clock clock;

    public ShopService(ShopRepository shops, UserRepository users, ImageStorage images, VehicleRepository vehicles,
                       BookingRepository bookings, Clock clock) {
        this.bookings = bookings;
        this.clock = clock;
        this.images = images;
        this.vehicles = vehicles;
        this.shops = shops;
        this.users = users;
    }

    private void requireOwner(User owner) {
        if (!owner.isEnabled() || owner.getRole() != Role.SHOP_OWNER) {
            throw new AccessDeniedException("Shop owner access required");
        }
    }

    public Optional<ShopResponse> current(User owner) {
        requireOwner(owner);
        return shops.findByOwnerIdAndDeletedAtIsNull(owner.getId()).map(ShopResponse::from);
    }

    // Lock the owner because the first shop does not yet have a row to lock.
    private User lockOwner(Long id) {
        User owner = users.findLockedById(id).orElseThrow();
        requireOwner(owner);
        return owner;
    }

    @Transactional
    public boolean create(User account, @Valid ShopCreateRequest form, List<MultipartFile> photos) {
        User owner = lockOwner(account.getId());
        if (shops.findByOwnerIdAndDeletedAtIsNull(owner.getId()).isPresent()) return false;
        Shop shop = new Shop(owner, form.name().strip(), form.description().strip(), form.address().strip(),
                form.city().strip(), form.state().strip(), form.postalCode(), form.contactNumber());
        shop.addImages(images.save(photos));
        shops.save(shop);
        return true;
    }

    public List<ShopResponse> listings() {
        return shops.findByApprovalStatusAndDeletedAtIsNull(ShopApprovalStatus.APPROVED)
                .stream().map(ShopResponse::from).toList();
    }

    public Optional<ShopResponse> listing(Long id) {
        return shops.findByIdAndApprovalStatusAndDeletedAtIsNull(id, ShopApprovalStatus.APPROVED)
                .map(ShopResponse::from);
    }

    @Transactional
    public Shop lockOwnedShop(User account, Long shopId) {
        User owner = lockOwner(account.getId());
        return shops.findLockedByIdAndDeletedAtIsNull(shopId)
                .filter(shop -> shop.belongsTo(owner))
                .orElseThrow(() -> new AccessDeniedException("Shop unavailable"));
    }

    @Transactional
    public void delete(User account, Long shopId) {
        Shop shop = lockOwnedShop(account, shopId);
        var now = clock.instant();
        bookings.cancelHolds(shopId, null, now);
        vehicles.retireAll(shopId, now);
        shop.softDelete();
    }

    @Transactional
    public void addPhotos(User account, Long shopId, List<MultipartFile> photos) {
        Shop shop = lockOwnedShop(account, shopId);
        if (photos == null || shop.getImages().size() + photos.size() > 5) {
            throw new UploadException("A shop can have up to five photos.");
        }
        shop.addImages(images.save(photos));
    }

    @Transactional
    public boolean resubmit(User account, Long id, int revision, @Valid ShopCreateRequest form) {
        Shop shop = lockOwnedShop(account, id);
        if (shop.getApprovalStatus() != ShopApprovalStatus.REJECTED || shop.getRevision() != revision) return false;
        shop.resubmit(form.name().strip(), form.description().strip(), form.address().strip(),
                form.city().strip(), form.state().strip(), form.postalCode(), form.contactNumber());
        return true;
    }
}
