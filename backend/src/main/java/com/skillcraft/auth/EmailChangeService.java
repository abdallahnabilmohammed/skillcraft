package com.skillcraft.auth;

import com.skillcraft.exception.DomainExceptions;
import com.skillcraft.exception.SkillCraftException;
import com.skillcraft.notification.AuthEmailEvent;
import com.skillcraft.security.TokenHashUtil;
import com.skillcraft.user.AccountStatus;
import com.skillcraft.user.User;
import com.skillcraft.user.UserRepository;
import java.time.Instant;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class EmailChangeService {

    private static final long EMAIL_CHANGE_TOKEN_HOURS = 1L;

    private final UserRepository userRepository;
    private final EmailChangeRequestRepository emailChangeRequestRepository;
    private final ApplicationEventPublisher eventPublisher;
    private final TransactionTemplate requiresNewTx;
    private final String frontendBaseUrl;

    public EmailChangeService(
            UserRepository userRepository,
            EmailChangeRequestRepository emailChangeRequestRepository,
            ApplicationEventPublisher eventPublisher,
            PlatformTransactionManager transactionManager,
            @Value("${skillcraft.frontend.base-url:http://localhost:5173}") String frontendBaseUrl
    ) {
        this.userRepository = userRepository;
        this.emailChangeRequestRepository = emailChangeRequestRepository;
        this.eventPublisher = eventPublisher;
        this.requiresNewTx = new TransactionTemplate(transactionManager);
        this.requiresNewTx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.frontendBaseUrl = frontendBaseUrl.endsWith("/")
                ? frontendBaseUrl.substring(0, frontendBaseUrl.length() - 1)
                : frontendBaseUrl;
    }

    @Transactional
    public void requestEmailChange(Long userId, String newEmail) {
        Instant now = Instant.now();
        User user = userRepository.findById(userId)
                .orElseThrow(() -> DomainExceptions.notFound("USER_NOT_FOUND", "User not found."));

        String normalizedNew = User.normalizeEmail(newEmail);
        if (normalizedNew.equals(user.getEmailNormalized())) {
            throw DomainExceptions.badRequest("SAME_EMAIL", "The new email address must differ from your current email address.");
        }
        if (userRepository.existsByEmailNormalized(normalizedNew)) {
            throw DomainExceptions.conflict(
                    "EMAIL_ALREADY_REGISTERED",
                    "This email address is already registered. Please use another address or log in."
            );
        }

        // Lazily expire stale pending reservations before reserving (Revision 3 §11)
        emailChangeRequestRepository.expireStalePendingRequests(userId, normalizedNew, now);

        // Cancel user's own previous active pending request, if any
        emailChangeRequestRepository.findByUserIdAndStatus(userId, EmailChangeStatus.PENDING)
                .ifPresent(existing -> {
                    existing.markCancelled(now);
                    emailChangeRequestRepository.saveAndFlush(existing);
                });

        String rawToken = TokenHashUtil.generateOpaqueToken();
        EmailChangeRequest request = new EmailChangeRequest(
                user,
                newEmail,
                TokenHashUtil.sha256Hex(rawToken),
                now,
                now.plusSeconds(EMAIL_CHANGE_TOKEN_HOURS * 3600L)
        );

        try {
            emailChangeRequestRepository.saveAndFlush(request);
        } catch (DataIntegrityViolationException ex) {
            throw DomainExceptions.conflict(
                    "EMAIL_RESERVATION_CONFLICT",
                    "This email address currently has a pending verification request. Please try again later."
            );
        }

        String confirmLink = frontendBaseUrl + "/verify-email-change?token=" + rawToken;
        eventPublisher.publishEvent(new AuthEmailEvent(
                request.getNewEmail(),
                "SkillCraft — Verify Your New Email Address",
                "Hello " + user.getDisplayName() + ",\n\n"
                        + "Please confirm your email change using this single-use link (valid for 1 hour):\n"
                        + confirmLink + "\n\n"
                        + "Your previous email remains active until verification succeeds."
        ));
    }

    @Transactional
    public void cancelPendingEmailChange(Long userId) {
        Instant now = Instant.now();
        EmailChangeRequest pending = emailChangeRequestRepository.findByUserIdAndStatus(userId, EmailChangeStatus.PENDING)
                .orElseThrow(() -> DomainExceptions.notFound("NO_PENDING_EMAIL_CHANGE", "No pending email change request found."));
        pending.markCancelled(now);
        emailChangeRequestRepository.save(pending);
    }

    public void verifyEmailChange(String rawToken) {
        Instant now = Instant.now();
        String hash = TokenHashUtil.sha256Hex(rawToken.trim());

        Long[] conflictRequestId = new Long[1];
        SkillCraftException deferredError;
        try {
            // H4: Return deferred SkillCraftException so EXPIRED / CANCELLED transitions commit instead of rolling back
            deferredError = requiresNewTx.execute(status -> {
                EmailChangeRequest req = emailChangeRequestRepository.findWithUserByTokenHash(hash)
                        .orElseThrow(() -> DomainExceptions.badRequest("INVALID_EMAIL_CHANGE_TOKEN", "Email change verification link is invalid."));

                if (req.getStatus() != EmailChangeStatus.PENDING) {
                    throw DomainExceptions.badRequest("EMAIL_CHANGE_NOT_PENDING", "This email change request is no longer pending.");
                }

                if (!now.isBefore(req.getExpiresAt())) {
                    req.markExpired(now);
                    emailChangeRequestRepository.saveAndFlush(req);
                    conflictRequestId[0] = null;
                    return DomainExceptions.badRequest("EXPIRED_EMAIL_CHANGE_TOKEN", "Email change verification link has expired.");
                }

                User user = req.getUser();
                if (user.getAccountStatus() != AccountStatus.ACTIVE) {
                    throw DomainExceptions.forbidden("ACCOUNT_DEACTIVATED", "Account is deactivated.");
                }

                conflictRequestId[0] = req.getId();
                if (userRepository.existsByEmailNormalized(req.getNewEmailNormalized())) {
                    req.markCancelled(now);
                    emailChangeRequestRepository.saveAndFlush(req);
                    conflictRequestId[0] = null;
                    return DomainExceptions.conflict(
                            "EMAIL_ALREADY_REGISTERED",
                            "This email address is no longer available. Your previous email remains active."
                    );
                }

                user.updateEmail(req.getNewEmail(), now);
                userRepository.saveAndFlush(user);

                req.markVerified(now);
                emailChangeRequestRepository.saveAndFlush(req);
                conflictRequestId[0] = null;
                return null;
            });
        } catch (DataIntegrityViolationException ex) {
            if (conflictRequestId[0] != null) {
                requiresNewTx.executeWithoutResult(status ->
                        emailChangeRequestRepository.findById(conflictRequestId[0]).ifPresent(req -> {
                            if (req.getStatus() == EmailChangeStatus.PENDING) {
                                req.markCancelled(Instant.now());
                                emailChangeRequestRepository.save(req);
                            }
                        })
                );
            }
            throw DomainExceptions.conflict(
                    "EMAIL_ALREADY_REGISTERED",
                    "This email address was registered by another account. Your previous email remains active."
            );
        }

        if (deferredError != null) {
            throw deferredError;
        }
    }
}
