package com.skillcraft.user;

import com.skillcraft.auth.EmailChangeService;
import com.skillcraft.common.MessageResponse;
import com.skillcraft.security.CookieHelper;
import com.skillcraft.security.SkillCraftPrincipal;
import com.skillcraft.user.dto.ChangePasswordRequest;
import com.skillcraft.user.dto.MeResponse;
import com.skillcraft.user.dto.RequestEmailChangeRequest;
import com.skillcraft.user.dto.UpdateProfileRequest;
import com.skillcraft.user.dto.VerifyEmailChangeRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1/me")
public class MeController {

    private final UserProfileService userProfileService;
    private final EmailChangeService emailChangeService;
    private final CookieHelper cookieHelper;

    public MeController(
            UserProfileService userProfileService,
            EmailChangeService emailChangeService,
            CookieHelper cookieHelper
    ) {
        this.userProfileService = userProfileService;
        this.emailChangeService = emailChangeService;
        this.cookieHelper = cookieHelper;
    }

    @GetMapping
    public ResponseEntity<MeResponse> getMe(@AuthenticationPrincipal SkillCraftPrincipal principal) {
        return ResponseEntity.ok(userProfileService.getMe(principal.userId()));
    }

    @PatchMapping("/profile")
    public ResponseEntity<MeResponse> updateProfile(
            @AuthenticationPrincipal SkillCraftPrincipal principal,
            @Valid @RequestBody UpdateProfileRequest request
    ) {
        return ResponseEntity.ok(userProfileService.updateProfile(principal.userId(), request));
    }

    @PostMapping(value = "/profile/avatar", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<MeResponse> uploadAvatar(
            @AuthenticationPrincipal SkillCraftPrincipal principal,
            @RequestParam("file") MultipartFile file
    ) {
        return ResponseEntity.ok(userProfileService.uploadAvatar(principal.userId(), file));
    }

    @PutMapping("/password")
    public ResponseEntity<MessageResponse> changePassword(
            @AuthenticationPrincipal SkillCraftPrincipal principal,
            @Valid @RequestBody ChangePasswordRequest request,
            HttpServletResponse httpResponse
    ) {
        userProfileService.changePassword(principal.userId(), request);
        cookieHelper.clearRefreshTokenCookie(httpResponse);
        cookieHelper.clearMediaTokenCookie(httpResponse);
        return ResponseEntity.ok(new MessageResponse("Password changed successfully. All sessions have been signed out; please log in again."));
    }

    @PostMapping("/email-change")
    public ResponseEntity<MessageResponse> requestEmailChange(
            @AuthenticationPrincipal SkillCraftPrincipal principal,
            @Valid @RequestBody RequestEmailChangeRequest request
    ) {
        emailChangeService.requestEmailChange(principal.userId(), request.newEmail());
        return ResponseEntity.ok(new MessageResponse("Verification link sent to your new email address. Your current email remains active until verified."));
    }

    @DeleteMapping("/email-change")
    public ResponseEntity<MessageResponse> cancelPendingEmailChange(
            @AuthenticationPrincipal SkillCraftPrincipal principal
    ) {
        emailChangeService.cancelPendingEmailChange(principal.userId());
        return ResponseEntity.ok(new MessageResponse("Pending email change request has been cancelled."));
    }

    @PostMapping("/email-change/verify")
    public ResponseEntity<MessageResponse> verifyEmailChange(
            @Valid @RequestBody VerifyEmailChangeRequest request
    ) {
        emailChangeService.verifyEmailChange(request.token());
        return ResponseEntity.ok(new MessageResponse("Email address updated and verified successfully."));
    }

    @PostMapping("/instructor-application/reapply")
    @PreAuthorize("hasRole('INSTRUCTOR_UNAPPROVED')")
    public ResponseEntity<MeResponse> reapplyAsInstructor(
            @AuthenticationPrincipal SkillCraftPrincipal principal
    ) {
        return ResponseEntity.ok(userProfileService.reapplyAsInstructor(principal.userId()));
    }
}
