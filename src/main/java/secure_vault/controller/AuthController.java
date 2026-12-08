package secure_vault.controller;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import secure_vault.dto.AuthDtos;
import secure_vault.dto.WebAuthnDtos;
import secure_vault.security.SecurityUtil;
import secure_vault.service.AuthService;
import secure_vault.service.WebAuthnService;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;
    private final WebAuthnService webAuthnService;

    @PostMapping("/register")
    public ResponseEntity<AuthDtos.AuthResponse> register(
            @Valid @RequestBody AuthDtos.RegisterRequest request,
            HttpServletRequest httpReq) {
        return ResponseEntity.status(HttpStatus.CREATED).body(authService.register(request, httpReq));
    }

    @PostMapping("/login")
    public ResponseEntity<AuthDtos.AuthResponse> login(
            @Valid @RequestBody AuthDtos.LoginRequest request,
            HttpServletRequest httpReq) {
        return ResponseEntity.ok(authService.login(request, httpReq));
    }

    @PostMapping("/2fa/verify-login")
    public ResponseEntity<AuthDtos.AuthResponse> verifyTwoFactorLogin(
            @Valid @RequestBody AuthDtos.TwoFactorLoginVerifyRequest request,
            HttpServletRequest httpReq) {
        return ResponseEntity.ok(authService.verifyTwoFactorLogin(request, httpReq));
    }

    @PostMapping("/refresh")
    public ResponseEntity<AuthDtos.AuthResponse> refresh(
            @Valid @RequestBody AuthDtos.RefreshRequest request,
            HttpServletRequest httpReq) {
        return ResponseEntity.ok(authService.refresh(request, httpReq));
    }

    @PostMapping("/logout")
    public ResponseEntity<AuthDtos.MessageResponse> logout(
            @RequestBody(required = false) AuthDtos.RefreshRequest request,
            HttpServletRequest httpReq) {
        authService.logout(request, httpReq);
        return ResponseEntity.ok(new AuthDtos.MessageResponse("Logged out successfully."));
    }

    @PostMapping("/verify-email")
    public ResponseEntity<AuthDtos.MessageResponse> verifyEmail(
            @Valid @RequestBody AuthDtos.VerifyEmailRequest request,
            HttpServletRequest httpReq) {
        authService.verifyEmail(request.token(), httpReq);
        return ResponseEntity.ok(new AuthDtos.MessageResponse("Email verified successfully."));
    }

    @PostMapping("/resend-verification")
    public ResponseEntity<AuthDtos.MessageResponse> resendVerification() {
        authService.resendVerification(SecurityUtil.getCurrentUserId());
        return ResponseEntity.ok(new AuthDtos.MessageResponse("Verification email dispatched."));
    }

    @PostMapping("/forgot-password")
    public ResponseEntity<AuthDtos.MessageResponse> forgotPassword(
            @Valid @RequestBody AuthDtos.ForgotPasswordRequest request,
            HttpServletRequest httpReq) {
        authService.forgotPassword(request, httpReq);
        return ResponseEntity.ok(new AuthDtos.MessageResponse(
                "If an account with that email exists, password reset instructions have been sent."));
    }

    @PostMapping("/reset-password")
    public ResponseEntity<AuthDtos.MessageResponse> resetPassword(
            @Valid @RequestBody AuthDtos.ResetPasswordRequest request,
            HttpServletRequest httpReq) {
        authService.resetPassword(request, httpReq);
        return ResponseEntity.ok(new AuthDtos.MessageResponse("Password has been reset successfully."));
    }

    @PostMapping("/oauth/google")
    public ResponseEntity<AuthDtos.AuthResponse> googleLogin(
            @Valid @RequestBody AuthDtos.GoogleAuthRequest request,
            HttpServletRequest httpReq) {
        return ResponseEntity.ok(authService.authenticateWithGoogle(request, httpReq));
    }

    @PostMapping("/webauthn/login/options")
    public ResponseEntity<WebAuthnDtos.LoginOptionsResponse> webAuthnLoginOptions(
            @RequestBody(required = false) WebAuthnDtos.LoginOptionsRequest request) {
        String email = request != null ? request.email() : null;
        return ResponseEntity.ok(webAuthnService.startLogin(email));
    }

    @PostMapping("/webauthn/login/verify")
    public ResponseEntity<AuthDtos.AuthResponse> webAuthnLoginVerify(
            @Valid @RequestBody WebAuthnDtos.LoginFinishRequest request,
            HttpServletRequest httpReq) {
        return ResponseEntity.ok(authService.finishWebAuthnLogin(request, httpReq));
    }
}
