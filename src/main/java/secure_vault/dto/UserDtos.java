package secure_vault.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.Instant;

public final class UserDtos {

    private UserDtos() {}

    public record UpdateProfileRequest(
            @NotBlank(message = "Full name is required")
            @Size(min = 2, max = 120, message = "Full name must be between 2 and 120 characters")
            String fullName,

            @Size(max = 500, message = "Avatar URL must be at most 500 characters")
            String avatarUrl
    ) {}

    public record ChangePasswordRequest(
            String currentPassword,

            @NotBlank(message = "New password is required")
            @Size(min = 8, max = 100, message = "Password must be at least 8 characters")
            @Pattern(
                    regexp = "^(?=.*[a-z])(?=.*[A-Z])(?=.*\\d).+$",
                    message = "Password must contain at least one uppercase letter, one lowercase letter, and one digit"
            )
            String newPassword
    ) {}

    public record PasskeySummaryResponse(
            Long id,
            String label,
            String transports,
            Instant createdAt,
            Instant lastUsedAt
    ) {}

    public record SessionSummaryResponse(
            Long id,
            String userAgent,
            String ipAddress,
            Instant expiresAt,
            Instant createdAt
    ) {}
}
