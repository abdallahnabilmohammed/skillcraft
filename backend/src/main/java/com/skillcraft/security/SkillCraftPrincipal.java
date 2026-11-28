package com.skillcraft.security;

import com.skillcraft.user.InstructorApprovalStatus;
import com.skillcraft.user.UserRole;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

public record SkillCraftPrincipal(
        Long userId,
        String email,
        UserRole role,
        InstructorApprovalStatus instructorApprovalStatus,
        UUID sessionId,
        int tokenVersion
) {

    public Collection<? extends GrantedAuthority> getAuthorities() {
        if (role == UserRole.INSTRUCTOR) {
            if (instructorApprovalStatus == InstructorApprovalStatus.APPROVED) {
                return List.of(new SimpleGrantedAuthority("ROLE_INSTRUCTOR"));
            }
            return List.of(new SimpleGrantedAuthority("ROLE_INSTRUCTOR_UNAPPROVED"));
        }
        return List.of(new SimpleGrantedAuthority("ROLE_" + role.name()));
    }
}
