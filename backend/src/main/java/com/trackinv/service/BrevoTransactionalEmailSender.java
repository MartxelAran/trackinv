package com.trackinv.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.List;

@Service
public class BrevoTransactionalEmailSender {
    private static final Logger log = LoggerFactory.getLogger(BrevoTransactionalEmailSender.class);

    private final RestClient client;
    private final String apiKey;
    private final String senderEmail;

    public BrevoTransactionalEmailSender(
            @Value("${trackinv.mail.brevo-api-key:}") String apiKey,
            @Value("${trackinv.mail.from:}") String senderEmail) {
        this.apiKey = apiKey;
        this.senderEmail = senderEmail;

        var factory = new JdkClientHttpRequestFactory(HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(5)).build());
        factory.setReadTimeout(Duration.ofSeconds(10));
        this.client = RestClient.builder()
                .baseUrl("https://api.brevo.com/v3")
                .requestFactory(factory)
                .defaultHeader("api-key", apiKey)
                .build();
    }

    public boolean available() {
        return !apiKey.isBlank() && !senderEmail.isBlank();
    }

    public void send(String recipient, String subject, String text) {
        if (!available()) throw new DeliveryException();

        var request = new EmailRequest(
                new Sender(senderEmail, "Trackinv"),
                List.of(new Recipient(recipient)),
                subject,
                text);
        try {
            HttpStatusCode status = client.post()
                    .uri("/smtp/email")
                    .contentType(MediaType.APPLICATION_JSON)
                    .accept(MediaType.APPLICATION_JSON)
                    .body(request)
                    .retrieve()
                    .toBodilessEntity()
                    .getStatusCode();
            if (!status.is2xxSuccessful()) {
                log.warn("Brevo email API returned HTTP {}", status.value());
                throw new DeliveryException();
            }
        } catch (RestClientResponseException exception) {
            log.warn("Brevo email API rejected the message with HTTP {}", exception.getStatusCode().value());
            throw new DeliveryException();
        } catch (RestClientException exception) {
            log.warn("Brevo email API request failed ({})", exception.getClass().getSimpleName());
            throw new DeliveryException();
        }
    }

    private record EmailRequest(Sender sender, List<Recipient> to, String subject, String textContent) {}
    private record Sender(String email, String name) {}
    private record Recipient(String email) {}

    static final class DeliveryException extends RuntimeException {}
}
