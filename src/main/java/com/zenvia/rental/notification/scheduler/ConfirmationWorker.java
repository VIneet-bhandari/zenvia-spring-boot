package com.zenvia.rental.notification.scheduler;

import com.zenvia.rental.notification.dto.Confirmation;
import com.zenvia.rental.notification.repository.NotificationRepository;
import com.zenvia.rental.notification.service.DeliveryQueue;
import jakarta.mail.MessagingException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.thymeleaf.context.Context;
import org.thymeleaf.spring6.SpringTemplateEngine;

import java.time.Clock;

@Component
public class ConfirmationWorker {
    private static final Logger log = LoggerFactory.getLogger(ConfirmationWorker.class);
    private final NotificationRepository notifications;
    private final DeliveryQueue queue;
    private final SpringTemplateEngine templates;
    private final JavaMailSender sender;
    private final String from;
    private final Clock clock;

    public ConfirmationWorker(NotificationRepository notifications, DeliveryQueue queue,
                              SpringTemplateEngine templates, ObjectProvider<JavaMailSender> mail,
                              @Value("${spring.mail.username:}") String from, Clock clock) {
        this.notifications = notifications;
        this.queue = queue;
        this.templates = templates;
        this.sender = mail.getIfAvailable();
        this.from = from;
        this.clock = clock;
    }

    @Scheduled(initialDelay = 10000, fixedDelay = 10000)
    public void deliverDue() {
        if (sender == null || from.isBlank()) return;
        for (Long id : notifications.due(clock.instant(), PageRequest.of(0, 10))) {
            deliver(id);
        }
    }

    public void deliver(Long id) {
        if (sender == null || from.isBlank()) return;
        int attempt = queue.claim(id);
        if (attempt == 0) return;
        boolean delivered = false;
        try {
            send(notifications.confirmation(id).orElseThrow());
            delivered = true;
        } catch (MessagingException | RuntimeException failure) {
            log.warn("Confirmation {} attempt {} failed ({})", id, attempt, failure.getClass().getSimpleName());
        }
        queue.finish(id, attempt, delivered);
    }

    private void send(Confirmation ride) throws MessagingException {
        var context = new Context();
        context.setVariable("ride", ride);
        String html = templates.process("email/confirmation", context);
        var message = sender.createMimeMessage();
        var helper = new MimeMessageHelper(message, "UTF-8");
        helper.setFrom(from);
        helper.setTo(ride.email());
        helper.setSubject("Your Zenvia booking is confirmed · " + ride.reference());
        helper.setText(html, true);
        sender.send(message);
    }
}
