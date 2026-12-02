package com.skillcraft.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.skillcraft.exception.SkillCraftException;
import com.skillcraft.security.TokenHashUtil;
import com.skillcraft.user.User;
import com.skillcraft.user.UserRepository;
import com.skillcraft.user.UserRole;
import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.SimpleTransactionStatus;

class EmailChangeServiceTest {

    @Test
    void verifyEmailChangeCommitsExpiredAndCancelledTransitionsBeforeThrowingPerM4() {
        UserRepository userRepo = mock(UserRepository.class);
        EmailChangeRequestRepository reqRepo = mock(EmailChangeRequestRepository.class);
        ApplicationEventPublisher publisher = mock(ApplicationEventPublisher.class);
        PlatformTransactionManager txManager = mock(PlatformTransactionManager.class);

        when(txManager.getTransaction(any())).thenAnswer(inv -> new SimpleTransactionStatus());

        EmailChangeService service = new EmailChangeService(
                userRepo, reqRepo, publisher, txManager, "http://localhost:5173");

        Instant now = Instant.now();
        User user = new User("old@example.com", "$hash", "User", UserRole.STUDENT, now.minusSeconds(7200));
        ReflectionTestUtils.setField(user, "id", 10L);

        // 1. Expired request -> must commit EXPIRED (txManager.commit called, rollback NOT called)
        String rawExpired = "expired-email-token";
        EmailChangeRequest expiredReq = new EmailChangeRequest(
                user, "new1@example.com", TokenHashUtil.sha256Hex(rawExpired),
                now.minusSeconds(7200), now.minusSeconds(60));
        when(reqRepo.findWithUserByTokenHash(TokenHashUtil.sha256Hex(rawExpired)))
                .thenReturn(Optional.of(expiredReq));

        assertThatThrownBy(() -> service.verifyEmailChange(rawExpired))
                .isInstanceOf(SkillCraftException.class)
                .satisfies(ex -> {
                    SkillCraftException sce = (SkillCraftException) ex;
                    assertThat(sce.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(sce.getErrorCode()).isEqualTo("EXPIRED_EMAIL_CHANGE_TOKEN");
                });
        assertThat(expiredReq.getStatus()).isEqualTo(EmailChangeStatus.EXPIRED);
        verify(reqRepo).saveAndFlush(expiredReq);
        verify(txManager).commit(any(TransactionStatus.class));

        // 2. Conflicting email already registered -> must commit CANCELLED before throwing 409
        String rawConflict = "conflict-email-token";
        EmailChangeRequest conflictReq = new EmailChangeRequest(
                user, "taken@example.com", TokenHashUtil.sha256Hex(rawConflict),
                now.minusSeconds(60), now.plusSeconds(3540));
        ReflectionTestUtils.setField(conflictReq, "id", 99L);
        when(reqRepo.findWithUserByTokenHash(TokenHashUtil.sha256Hex(rawConflict)))
                .thenReturn(Optional.of(conflictReq));
        when(userRepo.existsByEmailNormalized("taken@example.com")).thenReturn(true);

        assertThatThrownBy(() -> service.verifyEmailChange(rawConflict))
                .isInstanceOf(SkillCraftException.class)
                .satisfies(ex -> {
                    SkillCraftException sce = (SkillCraftException) ex;
                    assertThat(sce.getStatus()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(sce.getErrorCode()).isEqualTo("EMAIL_ALREADY_REGISTERED");
                });
        assertThat(conflictReq.getStatus()).isEqualTo(EmailChangeStatus.CANCELLED);
        verify(reqRepo).saveAndFlush(conflictReq);
    }
}
