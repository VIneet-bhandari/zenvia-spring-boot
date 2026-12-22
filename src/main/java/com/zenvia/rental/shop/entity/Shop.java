package com.zenvia.rental.shop.entity;

import com.zenvia.rental.shop.enums.ShopApprovalStatus;
import com.zenvia.rental.user.entity.User;
import jakarta.persistence.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.type.SqlTypes;
import java.time.Instant;
import java.util.List;
import java.util.ArrayList;

@Entity
@Table(name = "shops")
public class Shop {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "owner_id")
    private User owner;

    private String name;
    private String description;
    private String address;
    private String city;
    private String state;
    private String postalCode;
    private String contactNumber;
    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "shop_images", joinColumns = @JoinColumn(name = "shop_id"))
    @OrderColumn(name = "display_order")
    @Column(name = "image_url")
    private List<String> images = new ArrayList<>();

    public List<String> getImages() { return List.copyOf(images); }
    public void addImages(List<String> urls) { images.addAll(urls); }

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    private ShopApprovalStatus approvalStatus = ShopApprovalStatus.PENDING_APPROVAL;

    @CreationTimestamp private Instant createdAt;
    @UpdateTimestamp private Instant updatedAt;
    private Instant deletedAt;
    private String rejectionReason;
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "reviewed_by")
    private User reviewer;
    private Instant reviewedAt;
    @Version private int revision;

    protected Shop() {}

    public Shop(User owner, String name, String description, String address, String city,
                String state, String postalCode, String contactNumber) {
        this.owner = owner;
        setDetails(name, description, address, city, state, postalCode, contactNumber);
    }

    private void setDetails(String name, String description, String address, String city,
                            String state, String postalCode, String contactNumber) {
        this.name = name;
        this.description = description;
        this.address = address;
        this.city = city;
        this.state = state;
        this.postalCode = postalCode;
        this.contactNumber = contactNumber;
    }

    public void softDelete() { deletedAt = Instant.now(); }

    public void review(User admin, String reason) {
        if (deletedAt != null || approvalStatus != ShopApprovalStatus.PENDING_APPROVAL) {
            throw new IllegalStateException("Only pending shops can be reviewed");
        }
        approvalStatus = reason == null ? ShopApprovalStatus.APPROVED : ShopApprovalStatus.REJECTED;
        rejectionReason = reason;
        reviewer = admin;
        reviewedAt = Instant.now();
    }

    public void resubmit(String name, String description, String address, String city,
                         String state, String postalCode, String contactNumber) {
        if (deletedAt != null || approvalStatus != ShopApprovalStatus.REJECTED) {
            throw new IllegalStateException("Only rejected shops can be resubmitted");
        }
        setDetails(name, description, address, city, state, postalCode, contactNumber);
        approvalStatus = ShopApprovalStatus.PENDING_APPROVAL;
        rejectionReason = null;
        reviewer = null;
        reviewedAt = null;
    }

    public boolean belongsTo(User account) { return owner.getId().equals(account.getId()); }
    public int getRevision() { return revision; }
    public String getRejectionReason() { return rejectionReason; }

    public Long getId() { return id; }
    public String getName() { return name; }
    public String getDescription() { return description; }
    public String getAddress() { return address; }
    public String getCity() { return city; }
    public String getState() { return state; }
    public String getPostalCode() { return postalCode; }
    public String getContactNumber() { return contactNumber; }
    public ShopApprovalStatus getApprovalStatus() { return approvalStatus; }
}
