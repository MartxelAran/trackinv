package com.trackinv.service;

import com.trackinv.model.AppUser;
import com.trackinv.repository.AppUserRepository;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.net.URI;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.util.Base64;

@Service
public class EmailVerificationService {
    private final AppUserRepository users;
    private final BrevoTransactionalEmailSender brevo;
    private final ObjectProvider<JavaMailSender> smtp;
    private final Clock clock;
    private final String baseUrl, from;

    public EmailVerificationService(AppUserRepository users, BrevoTransactionalEmailSender brevo,
                                    ObjectProvider<JavaMailSender> smtp, Clock clock,
                                    @Value("${trackinv.public-url:http://localhost:5173}") String baseUrl,
                                    @Value("${trackinv.mail.from:}") String from) {
        this.users = users; this.brevo = brevo; this.smtp = smtp; this.clock = clock;
        this.baseUrl = baseUrl; this.from = from;
        URI uri = URI.create(baseUrl);
        if (uri.getHost() == null || uri.getRawQuery() != null || uri.getRawFragment() != null || uri.getUserInfo() != null
                || !(uri.getPath().isEmpty() || uri.getPath().equals("/"))
                || !("https".equals(uri.getScheme()) || ("http".equals(uri.getScheme())
                && (uri.getHost().equals("localhost") || uri.getHost().equals("127.0.0.1"))))) {
            throw new IllegalArgumentException("TRACKINV_PUBLIC_URL debe ser HTTPS (HTTP solo en localhost).");
        }
    }

    public boolean available() {
        return brevo.available() || (smtpAvailable() && !from.isBlank());
    }

    public void issue(AppUser user) {
        if (!available()) throw unavailable();
        byte[] bytes = new byte[32]; new SecureRandom().nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        user.setVerificationTokenHash(AuthThrottleService.key("email-verification", token));
        user.setVerificationExpiresAt(clock.instant().plus(Duration.ofHours(24)));
        user.setVerificationSentAt(clock.instant());
        // Fragment keeps the bearer token out of HTTP request URLs and referrer headers.
        String text = "Confirma tu email para acceder a Trackinv:\n\n" + baseUrl.replaceAll("/$", "")
                + "/verify-email#token=" + token + "\n\nEl enlace caduca en 24 horas y solo se puede usar una vez."
                + " Si no has solicitado esta cuenta, ignora este correo.";
        String subject = "Confirma tu email en Trackinv";
        if (brevo.available()) {
            try { brevo.send(user.getEmail(), subject, text); }
            catch (BrevoTransactionalEmailSender.DeliveryException exception) { throw unavailable(); }
            return;
        }

        JavaMailSender sender = smtpSender();
        if (sender == null || from.isBlank()) throw unavailable();
        var message = new SimpleMailMessage();
        message.setFrom(from); message.setTo(user.getEmail()); message.setSubject(subject); message.setText(text);
        try { sender.send(message); }
        catch (MailException exception) { throw unavailable(); }
    }

    @Transactional
    public void verify(String token) {
        var user = users.findByVerificationTokenHash(AuthThrottleService.key("email-verification", token))
                .orElseThrow(EmailVerificationService::invalidLink);
        if (user.getVerificationExpiresAt() == null || !user.getVerificationExpiresAt().isAfter(clock.instant())) throw invalidLink();
        user.setEmailVerified(true);
        user.setVerificationTokenHash(null); user.setVerificationExpiresAt(null);
    }

    @Transactional
    public void resend(String email) {
        var found = users.findByEmail(AuthThrottleService.normalize(email));
        if (found.isEmpty()) return;
        var user = users.lockById(found.get().getId()).orElseThrow();
        if (user.isEmailVerified()) return;
        if (user.getVerificationSentAt() != null && user.getVerificationSentAt().plusSeconds(60).isAfter(clock.instant())) return;
        issue(user);
    }

    private static ResponseStatusException unavailable() {
        return new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "El envío de correo no está disponible. Inténtalo más tarde.");
    }

    private boolean smtpAvailable() {
        JavaMailSender sender = smtpSender();
        return sender != null && (!(sender instanceof JavaMailSenderImpl javaMailSender)
                || (javaMailSender.getHost() != null && !javaMailSender.getHost().isBlank()));
    }

    private JavaMailSender smtpSender() { return smtp.getIfAvailable(); }

    private static ResponseStatusException invalidLink() {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, "El enlace ha caducado o ya no es válido. Solicita otro correo de confirmación.");
    }
}
