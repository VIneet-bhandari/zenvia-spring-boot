package com.zenvia.rental.vehicle.entity;

import com.zenvia.rental.shop.entity.Shop;
import com.zenvia.rental.vehicle.enums.VehicleType;
import jakarta.persistence.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "vehicles")
public class Vehicle {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private Shop shop;
    private String name;
    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "vehicle_type")
    private VehicleType type;
    private String registrationNumber;
    private Integer engineCapacityCc;
    private String engineDetails;
    private String description;
    @Column(precision = 12, scale = 2)
    private BigDecimal dailyPrice;
    @CreationTimestamp private Instant createdAt;
    @UpdateTimestamp private Instant updatedAt;
    private Instant deletedAt;

    @ElementCollection
    @CollectionTable(name = "vehicle_images", joinColumns = @JoinColumn(name = "vehicle_id"))
    @OrderColumn(name = "display_order")
    @Column(name = "image_url")
    private List<String> images = new ArrayList<>();

    protected Vehicle() {}

    public Vehicle(Shop shop, String name, VehicleType type, String registrationNumber,
                   Integer engineCapacityCc, String engineDetails, String description,
                   BigDecimal dailyPrice, List<String> urls) {
        this.shop = shop;
        this.name = name;
        this.type = type;
        this.registrationNumber = registrationNumber;
        this.engineCapacityCc = engineCapacityCc;
        this.engineDetails = engineDetails;
        this.description = description;
        this.dailyPrice = dailyPrice;
        images.addAll(urls);
    }

    public void softDelete() { deletedAt = Instant.now(); }
    public Long getId() { return id; }
    public boolean isDeleted() { return deletedAt != null; }
    public Long getShopId() { return shop.getId(); }
    public String getShopName() { return shop.getName(); }
    public String getName() { return name; }
    public VehicleType getType() { return type; }
    public String getRegistrationNumber() { return registrationNumber; }
    public Integer getEngineCapacityCc() { return engineCapacityCc; }
    public String getEngineDetails() { return engineDetails; }
    public String getDescription() { return description; }
    public BigDecimal getDailyPrice() { return dailyPrice; }
    public List<String> getImages() { return List.copyOf(images); }
}
