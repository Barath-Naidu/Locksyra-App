package secure_vault.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.Instant;

public final class FolderDtos {

    private FolderDtos() {}

    public record CreateFolderRequest(
            @NotBlank(message = "Folder name is required")
            @Size(min = 1, max = 120, message = "Folder name must be between 1 and 120 characters")
            String name,

            Long parentId,

            @Size(max = 24)
            String color
    ) {}

    public record RenameFolderRequest(
            @NotBlank(message = "Folder name is required")
            @Size(min = 1, max = 120, message = "Folder name must be between 1 and 120 characters")
            String name,

            @Size(max = 24)
            String color
    ) {}

    public record FolderResponse(
            Long id,
            String name,
            Long parentId,
            String parentName,
            String color,
            long documentCount,
            long subfolderCount,
            Instant createdAt,
            Instant updatedAt
    ) {}
}
