package com.skillcraft.security;

import static org.assertj.core.api.Assertions.assertThat;

import com.skillcraft.auth.dto.CancelPendingRegistrationRequest;
import com.skillcraft.auth.dto.LoginRequest;
import com.skillcraft.auth.dto.RegisterRequest;
import com.skillcraft.auth.dto.ResetPasswordRequest;
import com.skillcraft.user.dto.ChangePasswordRequest;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import java.util.Set;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

class PasswordPolicyTest {

    private static ValidatorFactory validatorFactory;
    private static Validator validator;

    @BeforeAll
    static void initValidator() {
        validatorFactory = Validation.buildDefaultValidatorFactory();
        validator = validatorFactory.getValidator();
    }

    @AfterAll
    static void closeValidator() {
        validatorFactory.close();
    }

    @Test
    void asciiBoundary72BytesAllowedAnd73BytesRejected() {
        String p72 = "a".repeat(72);
        String p73 = "a".repeat(73);

        assertThat(PasswordPolicy.utf8ByteLength(p72)).isEqualTo(72);
        assertThat(PasswordPolicy.isWithinUtf8ByteLimit(p72)).isTrue();
        assertThat(PasswordPolicy.utf8ByteLength(p73)).isEqualTo(73);
        assertThat(PasswordPolicy.isWithinUtf8ByteLimit(p73)).isFalse();

        Set<ConstraintViolation<RegisterRequest>> okViolations = validator.validate(
                new RegisterRequest("Alice", "alice@example.com", p72, p72));
        assertThat(okViolations).isEmpty();

        Set<ConstraintViolation<RegisterRequest>> tooLongViolations = validator.validate(
                new RegisterRequest("Alice", "alice@example.com", p73, p73));
        assertThat(tooLongViolations).isNotEmpty();
        assertThat(tooLongViolations).anyMatch(v -> v.getPropertyPath().toString().equals("password"));
    }

    @Test
    void arabicBoundary36CharsAllowedAnd37CharsRejected() {
        String ar36 = "\u0645".repeat(36); // 72 UTF-8 bytes
        String ar37 = "\u0645".repeat(37); // 74 UTF-8 bytes

        assertThat(PasswordPolicy.utf8ByteLength(ar36)).isEqualTo(72);
        assertThat(PasswordPolicy.isWithinUtf8ByteLimit(ar36)).isTrue();
        assertThat(PasswordPolicy.utf8ByteLength(ar37)).isEqualTo(74);
        assertThat(PasswordPolicy.isWithinUtf8ByteLimit(ar37)).isFalse();

        assertThat(validator.validate(new ResetPasswordRequest("tok", ar36, ar36))).isEmpty();
        Set<ConstraintViolation<ResetPasswordRequest>> violations = validator.validate(
                new ResetPasswordRequest("tok", ar37, ar37));
        assertThat(violations).anyMatch(v -> v.getPropertyPath().toString().equals("newPassword"));
    }

    @Test
    void emojiBoundary18CharsAllowedAnd19CharsRejected() {
        String emoji18 = "\uD83D\uDE00".repeat(18); // 36 Java chars, 72 UTF-8 bytes
        String emoji19 = "\uD83D\uDE00".repeat(19); // 38 Java chars, 76 UTF-8 bytes

        assertThat(PasswordPolicy.utf8ByteLength(emoji18)).isEqualTo(72);
        assertThat(PasswordPolicy.isWithinUtf8ByteLimit(emoji18)).isTrue();
        assertThat(PasswordPolicy.utf8ByteLength(emoji19)).isEqualTo(76);
        assertThat(PasswordPolicy.isWithinUtf8ByteLimit(emoji19)).isFalse();

        assertThat(validator.validate(new ChangePasswordRequest("oldpass123", emoji18, emoji18))).isEmpty();
        Set<ConstraintViolation<ChangePasswordRequest>> violations = validator.validate(
                new ChangePasswordRequest("oldpass123", emoji19, emoji19));
        assertThat(violations).anyMatch(v -> v.getPropertyPath().toString().equals("newPassword"));
    }

    @Test
    void verificationDtosAllowUpTo128CharsAndRejectOver128CharsForDosProtection() {
        String chars128 = "a".repeat(128);
        String chars129 = "a".repeat(129);

        assertThat(validator.validate(new LoginRequest("a@example.com", chars128, null))).isEmpty();
        assertThat(validator.validate(new LoginRequest("a@example.com", chars129, null))).isNotEmpty();

        assertThat(validator.validate(new CancelPendingRegistrationRequest("a@example.com", chars128, null))).isEmpty();
        assertThat(validator.validate(new CancelPendingRegistrationRequest("a@example.com", chars129, null))).isNotEmpty();

        assertThat(validator.validate(new ChangePasswordRequest(chars128, "validNew1", "validNew1"))).isEmpty();
        assertThat(validator.validate(new ChangePasswordRequest(chars129, "validNew1", "validNew1"))).isNotEmpty();
    }

    @Test
    void matchesSafelyPreventsBcryptSilentTruncationBypass() {
        BCryptPasswordEncoder encoder = new BCryptPasswordEncoder(4);
        String p72 = "a".repeat(72);
        String p73WithWrongSuffix = p72 + "X";
        String ar36 = "\u0645".repeat(36);
        String ar37WithWrongSuffix = ar36 + "\u0627";

        String hashAscii = encoder.encode(p72);
        String hashArabic = encoder.encode(ar36);

        // Confirm valid 72-byte passwords still match
        assertThat(PasswordPolicy.matchesSafely(encoder, p72, hashAscii)).isTrue();
        assertThat(PasswordPolicy.matchesSafely(encoder, ar36, hashArabic)).isTrue();

        // Raw BCrypt silently truncates and would return true, but matchesSafely must reject
        assertThat(PasswordPolicy.matchesSafely(encoder, p73WithWrongSuffix, hashAscii)).isFalse();
        assertThat(PasswordPolicy.matchesSafely(encoder, ar37WithWrongSuffix, hashArabic)).isFalse();
    }

    @Test
    void dummyBcryptHashIsValidStrength12Hash() {
        BCryptPasswordEncoder encoder = new BCryptPasswordEncoder(12);
        assertThat(PasswordPolicy.DUMMY_BCRYPT_HASH).startsWith("$2a$12$").hasSize(60);
        assertThat(encoder.matches("wrong-input", PasswordPolicy.DUMMY_BCRYPT_HASH)).isFalse();
    }
}
