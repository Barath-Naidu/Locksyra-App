package secure_vault.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.Instant;

public final class AuthDtos {

    private AuthDtos() {}

    public record RegisterRequest(
            @NotBlank(message = "Full name is required")
            @Size(min = 2, max = 120, message = "Full name must be between 2 and 120 characters")
            String fullName,

            @NotBlank(message = "Email is required")
            @Email(message = "Please enter a valid email address")
            @Size(max = 190)
            String email,

            @NotBlank(message = "Password is required")
            @Size(min = 8, max = 100, message = "Password must be at least 8 characters")
            @Pattern(
                    regexp = "^(?=.*[a-z])(?=.*[A-Z])(?=.*\\d).+$",
                    message = "Password must contain at least one uppercase letter, one lowercase letter, and one digit"
            )
            String password
    ) {}

    public record LoginRequest(
            @NotBlank(message = "Email is required")
            @Email(message = "Please enter a valid email address")
            String email,

            @NotBlank(message = "Password is required")
            String password
    ) {}

    public record RefreshRequest(
            @NotBlank(message = "Refresh token is required")
            String refreshToken
    ) {}

    public record VerifyEmailRequest(
            @NotBlank(message = "Verification token is required")
            String token
    ) {}

    public record ForgotPasswordRequest(
            @NotBlank(message = "Email is required")
            @Email(message = "Please enter a valid email address")
            String email
    ) {}

    public record ResetPasswordRequest(
            @NotBlank(message = "Reset token is required")
            String token,

            @NotBlank(message = "New password is required")
            @Size(min = 8, max = 100, message = "Password must be at least 8 characters")
            @Pattern(
                    regexp = "^(?=.*[a-z])(?=.*[A-Z])(?=.*\\d).+$",
                    message = "Password must contain at least one uppercase letter, one lowercase letter, and one digit"
            )
            String newPassword
    ) {}

    public record TwoFactorLoginVerifyRequest(
            @NotBlank(message = "MFA token is required")
            String mfaToken,

            @NotBlank(message = "Verification code is required")
            @Pattern(regexp = "\\d{6}", message = "Code must be 6 digits")
            String code
    ) {}

    public record TwoFactorSetupRequest(
            String currentPassword,

            @Pattern(regexp = "\\d{6}", message = "Current code must be 6 digits")
            String currentCode
    ) {}

    public record TwoFactorCodeRequest(
            @NotBlank(message = "Verification code is required")
            @Pattern(regexp = "\\d{6}", message = "Code must be 6 digits")
            String code
    ) {}

    public record TwoFactorDisableRequest(
            String currentPassword,

            @NotBlank(message = "Verification code is required")
            @Pattern(regexp = "\\d{6}", message = "Code must be 6 digits")
            String code
    ) {}

    public record GoogleAuthRequest(
            @NotBlank(message = "Google ID token is required")
            String idToken
    ) {}

    public record TwoFactorSetupResponse(
            String secret,
            String otpAuthUri
    ) {}

    public record UserProfileResponse(
            Long id,
            String email,
            String fullName,
            String avatarUrl,
            String role,
            boolean emailVerified,
            boolean twoFactorEnabled,
            boolean hasPassword,
            String oauthProvider,
            long storageQuotaBytes,
            long storageUsedBytes,
            Instant createdAt
    ) {}

    public record AuthResponse(
            boolean requiresTwoFactor,
            String mfaToken,
            String accessToken,
            String refreshToken,
            long expiresInSeconds,
            UserProfileResponse user
    ) {}

    public record MessageResponse(String message) {}
}
