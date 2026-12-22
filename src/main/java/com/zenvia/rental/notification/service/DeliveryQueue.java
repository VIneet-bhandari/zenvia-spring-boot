package com.zenvia.rental.notification.service;

import com.zenvia.rental.notification.repository.NotificationRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.Clock;

@Service
public class DeliveryQueue {
    private final NotificationRepository notifications;
    private final Clock clock;

    public DeliveryQueue(NotificationRepository notifications, Clock clock) {
        this.notifications = notifications;
        this.clock = clock;
    }

    @Transactional
    public int claim(Long id) {
        return notifications.findLockedById(id).orElseThrow().claim(clock.instant());
    }

    @Transactional
    public void finish(Long id, int attempt, boolean delivered) {
        notifications.findLockedById(id).orElseThrow().finish(attempt, clock.instant(), delivered);
    }
}
