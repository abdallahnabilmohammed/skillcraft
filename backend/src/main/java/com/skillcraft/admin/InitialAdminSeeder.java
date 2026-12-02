package com.skillcraft.admin;

import com.skillcraft.security.PasswordPolicy;
import com.skillcraft.user.User;
import com.skillcraft.user.UserRepository;
import com.skillcraft.user.UserRole;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@ConditionalOnProperty(name = "skillcraft.admin.seed-enabled", havingValue = "true", matchIfMissing = true)
public class InitialAdminSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(InitialAdminSeeder.class);

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final String adminEmail;
    private final String adminPassword;
    private final String adminDisplayName;

    public InitialAdminSeeder(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            @Value("${skillcraft.admin.email:}") String adminEmail,
            @Value("${skillcraft.admin.password:}") String adminPassword,
            @Value("${skillcraft.admin.display-name:SkillCraft Administrator}") String adminDisplayName
    ) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.adminEmail = adminEmail;
        this.adminPassword = adminPassword;
        this.adminDisplayName = adminDisplayName;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (userRepository.existsByRole(UserRole.ADMIN)) {
            log.debug("Initial administrator account already exists; skipping seeding.");
            return;
        }

        if (adminEmail == null || adminEmail.isBlank()) {
            throw new IllegalStateException("Initial administrator seeding requires SKILLCRAFT_ADMIN_EMAIL to be configured.");
        }
        if (adminPassword == null || adminPassword.length() < PasswordPolicy.MIN_PASSWORD_LENGTH) {
            throw new IllegalStateException("Initial administrator seeding requires SKILLCRAFT_ADMIN_PASSWORD with at least 8 characters.");
        }
        if (!PasswordPolicy.isWithinUtf8ByteLimit(adminPassword)) {
            throw new IllegalStateException("Initial administrator seeding requires SKILLCRAFT_ADMIN_PASSWORD not exceeding 72 UTF-8 bytes.");
        }

        String normalizedEmail = User.normalizeEmail(adminEmail);
        if (userRepository.existsByEmailNormalized(normalizedEmail)) {
            throw new IllegalStateException("Cannot seed initial administrator: configured email is already used by another account.");
        }

        String effectiveName = (adminDisplayName == null || adminDisplayName.isBlank())
                ? "SkillCraft Administrator"
                : adminDisplayName.trim();

        Instant now = Instant.now();
        User admin = new User(
                adminEmail.trim(),
                passwordEncoder.encode(adminPassword),
                effectiveName,
                UserRole.ADMIN,
                now
        );
        admin.markEmailVerified(now);
        userRepository.save(admin);

        log.info("Seeded initial administrator account: {}", admin.getEmail());
    }
}
