package secure_vault.controller;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import secure_vault.dto.AuthDtos;
import secure_vault.dto.UserDtos;
import secure_vault.dto.WebAuthnDtos;
import secure_vault.entity.WebAuthnCredential;
import secure_vault.security.SecurityUtil;
import secure_vault.service.UserService;
import secure_vault.service.WebAuthnService;

import java.util.List;

@RestController
@RequestMapping("/api/users")
@RequiredArgsConstructor
public class UserController {

    private final UserService userService;
    private final WebAuthnService webAuthnService;

    @GetMapping("/me")
    public ResponseEntity<AuthDtos.UserProfileResponse> getMe() {
        return ResponseEntity.ok(userService.getProfile(SecurityUtil.getCurrentUserId()));
    }

    @PutMapping("/me")
    public ResponseEntity<AuthDtos.UserProfileResponse> updateProfile(
            @Valid @RequestBody UserDtos.UpdateProfileRequest request,
            HttpServletRequest httpReq) {
        return ResponseEntity.ok(userService.updateProfile(SecurityUtil.getCurrentUserId(), request, httpReq));
    }

    @PutMapping("/me/password")
    public ResponseEntity<AuthDtos.MessageResponse> changePassword(
            @Valid @RequestBody UserDtos.ChangePasswordRequest request,
            HttpServletRequest httpReq) {
        userService.changePassword(SecurityUtil.getCurrentUserId(), request, httpReq);
        return ResponseEntity.ok(new AuthDtos.MessageResponse("Password updated successfully."));
    }

    @PostMapping("/me/2fa/setup")
    public ResponseEntity<AuthDtos.TwoFactorSetupResponse> setupTwoFactor(
            @Valid @RequestBody(required = false) AuthDtos.TwoFactorSetupRequest request) {
        return ResponseEntity.ok(userService.setupTwoFactor(SecurityUtil.getCurrentUserId(), request));
    }

    @PostMapping("/me/2fa/enable")
    public ResponseEntity<AuthDtos.UserProfileResponse> enableTwoFactor(
            @Valid @RequestBody AuthDtos.TwoFactorCodeRequest request,
            HttpServletRequest httpReq) {
        return ResponseEntity.ok(userService.enableTwoFactor(SecurityUtil.getCurrentUserId(), request, httpReq));
    }

    @PostMapping("/me/2fa/cancel")
    public ResponseEntity<AuthDtos.MessageResponse> cancelTwoFactorSetup() {
        userService.cancelTwoFactorSetup(SecurityUtil.getCurrentUserId());
        return ResponseEntity.ok(new AuthDtos.MessageResponse("Pending two-factor setup cancelled."));
    }

    @PostMapping("/me/2fa/disable")
    public ResponseEntity<AuthDtos.UserProfileResponse> disableTwoFactor(
            @Valid @RequestBody AuthDtos.TwoFactorDisableRequest request,
            HttpServletRequest httpReq) {
        return ResponseEntity.ok(userService.disableTwoFactor(SecurityUtil.getCurrentUserId(), request, httpReq));
    }

    @GetMapping("/me/passkeys")
    public ResponseEntity<List<UserDtos.PasskeySummaryResponse>> listPasskeys() {
        return ResponseEntity.ok(userService.listPasskeys(SecurityUtil.getCurrentUserId()));
    }

    @PostMapping("/me/passkeys/register/options")
    public ResponseEntity<WebAuthnDtos.RegisterOptionsResponse> startPasskeyRegistration() {
        return ResponseEntity.ok(webAuthnService.startRegistration(SecurityUtil.getCurrentUserId()));
    }

    @PostMapping("/me/passkeys/register/verify")
    public ResponseEntity<UserDtos.PasskeySummaryResponse> finishPasskeyRegistration(
            @Valid @RequestBody WebAuthnDtos.RegisterFinishRequest request,
            HttpServletRequest httpReq) {
        WebAuthnCredential saved = webAuthnService.finishRegistration(SecurityUtil.getCurrentUserId(), request, httpReq);
        return ResponseEntity.ok(new UserDtos.PasskeySummaryResponse(
                saved.getId(), saved.getLabel(), saved.getTransports(), saved.getCreatedAt(), saved.getLastUsedAt()));
    }

    @DeleteMapping("/me/passkeys/{id}")
    public ResponseEntity<AuthDtos.MessageResponse> deletePasskey(
            @PathVariable Long id,
            HttpServletRequest httpReq) {
        userService.deletePasskey(SecurityUtil.getCurrentUserId(), id, httpReq);
        return ResponseEntity.ok(new AuthDtos.MessageResponse("Passkey removed."));
    }

    @GetMapping("/me/sessions")
    public ResponseEntity<List<UserDtos.SessionSummaryResponse>> listSessions() {
        return ResponseEntity.ok(userService.listActiveSessions(SecurityUtil.getCurrentUserId()));
    }

    @DeleteMapping("/me/sessions/{id}")
    public ResponseEntity<AuthDtos.MessageResponse> revokeSession(
            @PathVariable Long id,
            HttpServletRequest httpReq) {
        userService.revokeSession(SecurityUtil.getCurrentUserId(), id, httpReq);
        return ResponseEntity.ok(new AuthDtos.MessageResponse("Session revoked."));
    }

    @PostMapping("/me/sessions/revoke-all")
    public ResponseEntity<AuthDtos.MessageResponse> revokeAllSessions(HttpServletRequest httpReq) {
        userService.revokeAllSessions(SecurityUtil.getCurrentUserId(), httpReq);
        return ResponseEntity.ok(new AuthDtos.MessageResponse("All other sessions have been signed out."));
    }
}
