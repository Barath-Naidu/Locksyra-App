package secure_vault.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;

public final class DocumentDtos {

    private DocumentDtos() {}

    public record DocumentResponse(
            Long id,
            String originalFilename,
            String displayName,
            String mimeType,
            String extension,
            long sizeBytes,
            String sha256Checksum,
            String description,
            boolean starred,
            boolean previewable,
            Long folderId,
            String folderName,
            String storageProvider,
            Instant createdAt,
            Instant updatedAt
    ) {}

    public record DocumentPageResponse(
            List<DocumentResponse> items,
            int page,
            int size,
            long totalElements,
            int totalPages
    ) {}

    public record RenameDocumentRequest(
            @NotBlank(message = "Document name is required")
            @Size(min = 1, max = 255, message = "Name must be at most 255 characters")
            String displayName,

            @Size(max = 500, message = "Description must be at most 500 characters")
            String description
    ) {}

    public record MoveDocumentRequest(
            Long folderId
    ) {}

    public record DashboardResponse(
            long totalDocuments,
            long totalFolders,
            long totalActiveShares,
            long storageUsedBytes,
            long storageQuotaBytes,
            List<DocumentResponse> recentDocuments,
            List<ActivityDtos.ActivityLogResponse> recentActivity
    ) {}
}
