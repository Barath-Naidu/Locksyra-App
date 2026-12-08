package secure_vault.dto;

import secure_vault.entity.ActivityAction;

import java.time.Instant;
import java.util.List;

public final class ActivityDtos {

    private ActivityDtos() {}

    public record ActivityLogResponse(
            Long id,
            ActivityAction action,
            Long documentId,
            String documentName,
            Long folderId,
            String details,
            String ipAddress,
            Instant createdAt
    ) {}

    public record ActivityPageResponse(
            List<ActivityLogResponse> items,
            int page,
            int size,
            long totalElements,
            int totalPages
    ) {}
}
