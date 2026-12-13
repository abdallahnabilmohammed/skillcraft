package com.skillcraft.notification;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;

@Service
public class EmailService {

    private static final Logger log = LoggerFactory.getLogger(EmailService.class);
    private static final URI BREVO_ENDPOINT = URI.create("https://api.brevo.com/v3/smtp/email");
    private static final URI RESEND_ENDPOINT = URI.create("https://api.resend.com/emails");

    private final JavaMailSender mailSender;
    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;
    private final String provider;
    private final String apiKey;
    private final String fromAddress;
    private final String fromName;

    public EmailService(
            JavaMailSender mailSender,
            ObjectMapper objectMapper,
            @Value("${skillcraft.mail.provider:smtp}") String provider,
            @Value("${skillcraft.mail.api-key:}") String apiKey,
            @Value("${skillcraft.mail.from:no-reply@skillcraft.local}") String fromAddress,
            @Value("${skillcraft.mail.from-name:SkillCraft}") String fromName
    ) {
        this.mailSender = mailSender;
        this.objectMapper = objectMapper;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .build();
        this.provider = provider == null ? "smtp" : provider.trim().toLowerCase();
        this.apiKey = apiKey == null ? "" : apiKey.trim();
        this.fromAddress = fromAddress;
        this.fromName = (fromName == null || fromName.isBlank()) ? "SkillCraft" : fromName.trim();
    }

    public void sendPlainText(String to, String subject, String body) {
        switch (provider) {
            case "brevo" -> sendViaBrevo(to, subject, body);
            case "resend" -> sendViaResend(to, subject, body);
            default -> sendViaSmtp(to, subject, body);
        }
    }

    private void sendViaSmtp(String to, String subject, String body) {
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(fromAddress);
        message.setTo(to);
        message.setSubject(subject);
        message.setText(body);
        try {
            mailSender.send(message);
            log.info("Email dispatched via SMTP to {} with subject '{}'", to, subject);
        } catch (MailException ex) {
            log.error("Failed to dispatch email via SMTP to {} with subject '{}': {}", to, subject, ex.getMessage());
        }
    }

    private void sendViaBrevo(String to, String subject, String body) {
        if (apiKey.isBlank()) {
            log.error("Cannot dispatch email via Brevo: SKILLCRAFT_MAIL_API_KEY is not configured.");
            return;
        }
        try {
            Map<String, Object> payload = Map.of(
                    "sender", Map.of("name", fromName, "email", fromAddress),
                    "to", List.of(Map.of("email", to)),
                    "subject", subject,
                    "textContent", body
            );
            String json = objectMapper.writeValueAsString(payload);
            HttpRequest request = HttpRequest.newBuilder(BREVO_ENDPOINT)
                    .timeout(Duration.ofSeconds(15))
                    .header("accept", "application/json")
                    .header("content-type", "application/json")
                    .header("api-key", apiKey)
                    .POST(HttpRequest.BodyPublishers.ofString(json, StandardCharsets.UTF_8))
                    .build();

            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (response.statusCode() >= 200 && response.statusCode() < 300) {
                log.info("Email dispatched via Brevo HTTP API to {} with subject '{}'", to, subject);
            } else {
                log.error("Brevo HTTP API rejected email to {} (status {}): {}", to, response.statusCode(), response.body());
            }
        } catch (Exception ex) {
            log.error("Failed to dispatch email via Brevo HTTP API to {} with subject '{}': {}", to, subject, ex.getMessage());
        }
    }

    private void sendViaResend(String to, String subject, String body) {
        if (apiKey.isBlank()) {
            log.error("Cannot dispatch email via Resend: SKILLCRAFT_MAIL_API_KEY is not configured.");
            return;
        }
        try {
            String formattedFrom = fromName + " <" + fromAddress + ">";
            Map<String, Object> payload = Map.of(
                    "from", formattedFrom,
                    "to", List.of(to),
                    "subject", subject,
                    "text", body
            );
            String json = objectMapper.writeValueAsString(payload);
            HttpRequest request = HttpRequest.newBuilder(RESEND_ENDPOINT)
                    .timeout(Duration.ofSeconds(15))
                    .header("accept", "application/json")
                    .header("content-type", "application/json")
                    .header("authorization", "Bearer " + apiKey)
                    .POST(HttpRequest.BodyPublishers.ofString(json, StandardCharsets.UTF_8))
                    .build();

            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (response.statusCode() >= 200 && response.statusCode() < 300) {
                log.info("Email dispatched via Resend HTTP API to {} with subject '{}'", to, subject);
            } else {
                log.error("Resend HTTP API rejected email to {} (status {}): {}", to, response.statusCode(), response.body());
            }
        } catch (Exception ex) {
            log.error("Failed to dispatch email via Resend HTTP API to {} with subject '{}': {}", to, subject, ex.getMessage());
        }
    }
}
