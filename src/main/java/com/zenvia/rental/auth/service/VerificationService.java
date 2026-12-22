package com.zenvia.rental.auth.service;

import com.zenvia.rental.user.repository.UserRepository;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.MailSender;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.HexFormat;
import java.util.UUID;

@Service
public class VerificationService {
    private final UserRepository users;
    private final MailSender mail;
    private final String from;

    public VerificationService(UserRepository users, ObjectProvider<MailSender> sender,
                               @Value("${spring.mail.username:}") String from) {
        this.users = users;
        this.mail = sender.getIfAvailable();
        this.from = from;
    }

    public boolean configured() { return mail != null && !from.isBlank(); }

    @Transactional
    public String issue(Long id) {
        var user = users.findLockedById(id).orElseThrow();
        Instant now = Instant.now();
        if (!configured() || !user.canSendVerification(now)) return null;
        String code = UUID.randomUUID().toString();
        user.startVerification(digest(code), now);
        return code;
    }

    // Called after issue() commits so SMTP never holds a database lock.
    public void deliver(String email, String code) {
        var message = new SimpleMailMessage();
        message.setFrom(from);
        message.setTo(email);
        message.setSubject("Verify your Zenvia email");
        message.setText("Enter this code in Zenvia within 15 minutes:\n" + code);
        mail.send(message);
    }

    @Transactional
    public boolean confirm(Long id, String code) {
        return users.findLockedById(id).orElseThrow().verify(digest(code.strip()), Instant.now());
    }

    private String digest(String code) {
        try {
            byte[] bytes = MessageDigest.getInstance("SHA-256").digest(code.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(bytes);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
