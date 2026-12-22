package com.zenvia.rental.booking.repository;

import com.zenvia.rental.booking.dto.DateRange;
import com.zenvia.rental.booking.entity.Booking;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.Lock;
import jakarta.persistence.LockModeType;
import org.springframework.data.repository.Repository;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.EntityGraph;

public interface BookingRepository extends Repository<Booking, Long> {
    Booking saveAndFlush(Booking booking);

    @Modifying
    @Query("""
        update Booking b set b.status = COMPLETED, b.updatedAt = :now
        where b.status = CONFIRMED and b.endDate < :today
        """)
    int completePastRentals(LocalDate today, Instant now);

    @Query("""
        select new com.zenvia.rental.booking.dto.BookingSummary(
            b.bookingReference, s.name, v.name, v.registrationNumber, b.customer.fullName,
            b.startDate, b.endDate, b.totalAmount, b.currency, b.status, b.expiresAt, n.status)
        from Booking b join b.vehicle v join v.shop s
        left join EmailNotification n on n.booking = b
        where (:ownerId is null or s.owner.id = :ownerId)
        order by b.createdAt desc, b.id desc
        """)
    List<com.zenvia.rental.booking.dto.BookingSummary> overview(Long ownerId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Booking> findLockedByBookingReferenceAndCustomer_Id(String reference, Long customerId);

    @Query("select b.vehicle.id from Booking b where b.gatewayOrderId = :orderId")
    Optional<Long> vehicleForOrder(String orderId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Booking> findLockedByGatewayOrderId(String orderId);

    @Query("""
        select count(b) from Booking b where b.vehicle.id = :vehicleId and b.bookingReference <> :reference
          and b.startDate <= :end and b.endDate >= :start
          and (b.status = CONFIRMED or (b.status = PENDING_PAYMENT and b.expiresAt > :now))
        """)
    long conflicts(Long vehicleId, String reference, LocalDate start, LocalDate end, Instant now);

    @Query("""
        select count(b) from Booking b
        where b.vehicle.registrationNumber = :registration and b.status = CONFIRMED
          and b.endDate >= :today
        """)
    long countOutstandingRentals(String registration, LocalDate today);

    @EntityGraph(attributePaths = "vehicle.shop")
    Optional<Booking> findByBookingReferenceAndCustomer_Id(String reference, Long customerId);

    @EntityGraph(attributePaths = "vehicle.shop")
    List<Booking> findByCustomer_IdOrderByCreatedAtDesc(Long customerId);

    @Modifying
    @Query("update Booking b set b.status = EXPIRED, b.updatedAt = :now where b.status = PENDING_PAYMENT and b.expiresAt <= :now")
    int expireDue(Instant now);

    @Modifying
    @Query("""
        update Booking b set b.status = CANCELLED, b.updatedAt = :now
        where b.status = PENDING_PAYMENT and b.expiresAt > :now and b.vehicle.id in
        (select v.id from Vehicle v where v.shop.id = :shopId and (:vehicleId is null or v.id = :vehicleId))
        """)
    int cancelHolds(Long shopId, Long vehicleId, Instant now);

    @Query("""
            select new com.zenvia.rental.booking.dto.DateRange(b.startDate, b.endDate)
            from Booking b
            where b.vehicle.id = :vehicleId
              and b.startDate <= :endDate and b.endDate >= :startDate
              and (b.status = CONFIRMED or (b.status = PENDING_PAYMENT and b.expiresAt > :now))
            """)
    List<DateRange> blockingRanges(Long vehicleId, LocalDate startDate, LocalDate endDate, Instant now);
}
