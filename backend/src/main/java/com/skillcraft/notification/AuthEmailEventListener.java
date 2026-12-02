package com.skillcraft.notification;

import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
public class AuthEmailEventListener {

    private final EmailService emailService;

    public AuthEmailEventListener(EmailService emailService) {
        this.emailService = emailService;
    }

    @Async("emailTaskExecutor")
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onAuthEmail(AuthEmailEvent event) {
        emailService.sendPlainText(event.recipientEmail(), event.subject(), event.body());
    }
}
