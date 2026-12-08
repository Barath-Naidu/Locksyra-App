package secure_vault.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import secure_vault.entity.SharePermission;
import secure_vault.entity.ShareType;

import java.time.Instant;

public final class ShareDtos {

    private ShareDtos() {}

    public record CreateUserShareRequest(
            @NotNull(message = "Document ID is required")
            Long documentId,

            @NotBlank(message = "Recipient email is required")
            @Email(message = "Please enter a valid recipient email")
            String recipientEmail,

            @NotNull(message = "Permission is required")
            SharePermission permission,

            @Min(value = 1, message = "Expiration must be at least 1 hour")
            @Max(value = 8760, message = "Expiration cannot exceed 1 year")
            Integer expiresInHours
    ) {}

    public record CreateLinkShareRequest(
            @NotNull(message = "Document ID is required")
            Long documentId,

            @NotNull(message = "Permission is required")
            SharePermission permission,

            @Min(value = 1, message = "Expiration must be at least 1 hour")
            @Max(value = 8760, message = "Expiration cannot exceed 1 year")
            Integer expiresInHours
    ) {}

    public record ShareResponse(
            Long id,
            Long documentId,
            String documentName,
            String documentExtension,
            String documentMimeType,
            long documentSizeBytes,
            String sharedByName,
            String sharedByEmail,
            String sharedWithName,
            String sharedWithEmail,
            ShareType shareType,
            SharePermission permission,
            String shareToken,
            Instant expiresAt,
            boolean revoked,
            boolean expired,
            boolean active,
            long accessCount,
            Instant lastAccessedAt,
            Instant createdAt
    ) {}

    public record PublicShareInfoResponse(
            String documentName,
            String extension,
            String mimeType,
            long sizeBytes,
            String sharedByName,
            SharePermission permission,
            boolean previewable,
            Instant expiresAt
    ) {}
}
