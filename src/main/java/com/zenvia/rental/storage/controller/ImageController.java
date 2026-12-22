package com.zenvia.rental.storage.controller;

import com.zenvia.rental.shop.enums.ShopApprovalStatus;
import com.zenvia.rental.shop.repository.ShopRepository;
import com.zenvia.rental.storage.service.ImageStorage;
import com.zenvia.rental.user.enums.Role;
import com.zenvia.rental.user.service.CurrentAccount;
import com.zenvia.rental.vehicle.repository.VehicleRepository;
import org.springframework.core.io.FileSystemResource;
import org.springframework.http.*;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.*;
import java.nio.file.Files;

@Controller
public class ImageController {
    private final ImageStorage storage;
    private final ShopRepository shops;
    private final VehicleRepository vehicles;
    private final CurrentAccount accounts;

    public ImageController(ImageStorage storage, ShopRepository shops, VehicleRepository vehicles, CurrentAccount accounts) {
        this.storage = storage;
        this.shops = shops;
        this.vehicles = vehicles;
        this.accounts = accounts;
    }

    @GetMapping("/media/{filename}")
    @ResponseBody
    public ResponseEntity<FileSystemResource> image(@PathVariable String filename, Authentication auth) {
        String url = "/media/" + filename;
        var shop = shops.shopForImage(url).or(() -> vehicles.shopForImage(url)).orElse(null);
        if (shop == null) return ResponseEntity.notFound().build();
        if (shop.getApprovalStatus() != ShopApprovalStatus.APPROVED) {
            if (auth == null) return ResponseEntity.notFound().build();
            var user = accounts.get(auth);
            if (user.getRole() != Role.ADMIN && !shop.belongsTo(user)) return ResponseEntity.notFound().build();
        }
        var file = storage.resolve(filename);
        if (!Files.isRegularFile(file)) return ResponseEntity.notFound().build();
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .contentType(filename.endsWith(".png") ? MediaType.IMAGE_PNG : MediaType.IMAGE_JPEG)
                .body(new FileSystemResource(file));
    }
}
