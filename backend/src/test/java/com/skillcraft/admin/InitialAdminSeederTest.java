package com.skillcraft.admin;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.skillcraft.user.User;
import com.skillcraft.user.UserRepository;
import com.skillcraft.user.UserRole;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.security.crypto.password.PasswordEncoder;

@ExtendWith(MockitoExtension.class)
class InitialAdminSeederTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Test
    void seedsAdminWhenPasswordIsExactly72Utf8Bytes() {
        String p72 = "a".repeat(72);
        when(userRepository.existsByRole(UserRole.ADMIN)).thenReturn(false);
        when(userRepository.existsByEmailNormalized("admin@skillcraft.local")).thenReturn(false);
        when(passwordEncoder.encode(p72)).thenReturn("$2a$12$encoded");

        InitialAdminSeeder seeder = new InitialAdminSeeder(
                userRepository, passwordEncoder, "admin@skillcraft.local", p72, "Admin");
        seeder.run(new DefaultApplicationArguments());

        verify(passwordEncoder).encode(p72);
        verify(userRepository).save(any(User.class));
    }

    @Test
    void rejectsAscii73ByteAdminPasswordBeforeCallingEncoder() {
        String p73 = "a".repeat(73);
        when(userRepository.existsByRole(UserRole.ADMIN)).thenReturn(false);

        InitialAdminSeeder seeder = new InitialAdminSeeder(
                userRepository, passwordEncoder, "admin@skillcraft.local", p73, "Admin");

        assertThatThrownBy(() -> seeder.run(new DefaultApplicationArguments()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("72 UTF-8 bytes");
        verify(passwordEncoder, never()).encode(any());
        verify(userRepository, never()).save(any());
    }

    @Test
    void rejectsArabic37CharAdminPasswordBeforeCallingEncoder() {
        String ar37 = "\u0645".repeat(37); // 74 UTF-8 bytes
        when(userRepository.existsByRole(UserRole.ADMIN)).thenReturn(false);

        InitialAdminSeeder seeder = new InitialAdminSeeder(
                userRepository, passwordEncoder, "admin@skillcraft.local", ar37, "Admin");

        assertThatThrownBy(() -> seeder.run(new DefaultApplicationArguments()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("72 UTF-8 bytes");
        verify(passwordEncoder, never()).encode(any());
    }
}
