package com.zenvia.rental.notification.repository;

import com.zenvia.rental.notification.dto.Confirmation;
import com.zenvia.rental.notification.entity.EmailNotification;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.domain.Pageable;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface NotificationRepository extends Repository<EmailNotification, Long> {
    EmailNotification save(EmailNotification notification);

    @Query("""
        select n.id from EmailNotification n
        where n.status in (PENDING, PROCESSING) and n.nextAttemptAt <= :now
        order by n.nextAttemptAt, n.id
        """)
    List<Long> due(Instant now, Pageable limit);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<EmailNotification> findLockedById(Long id);

    @Query("""
        select new com.zenvia.rental.notification.dto.Confirmation(
            c.email, c.fullName, b.bookingReference, s.name, s.address, s.city, s.state, s.postalCode,
            s.contactNumber, v.name, v.registrationNumber, b.startDate, b.endDate, b.totalDays,
            b.dailyPrice, b.totalAmount, b.currency, p.gatewayPaymentId)
        from EmailNotification n join n.booking b join b.customer c join b.vehicle v join v.shop s
        join Payment p on p.booking = b
        where n.id = :id and b.status in (CONFIRMED, COMPLETED) and p.status = SUCCESS
        """)
    Optional<Confirmation> confirmation(Long id);
}
