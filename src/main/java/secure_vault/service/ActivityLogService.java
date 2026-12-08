package secure_vault.service;

import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import secure_vault.dto.ActivityDtos;
import secure_vault.entity.ActivityAction;
import secure_vault.entity.ActivityLog;
import secure_vault.entity.User;
import secure_vault.repository.ActivityLogRepository;
import secure_vault.util.ClientMetadataUtil;

import java.util.List;

@Service
@RequiredArgsConstructor
public class ActivityLogService {

    private final ActivityLogRepository activityLogRepository;

    @Transactional
    public void log(User user, ActivityAction action, Long documentId, String documentName,
                    Long folderId, String details, HttpServletRequest request) {
        ActivityLog entry = ActivityLog.builder()
                .user(user)
                .action(action)
                .documentId(documentId)
                .documentName(documentName)
                .folderId(folderId)
                .details(details)
                .ipAddress(ClientMetadataUtil.extractIp(request))
                .userAgent(ClientMetadataUtil.extractUserAgent(request))
                .build();
        activityLogRepository.save(entry);
    }

    @Transactional(readOnly = true)
    public ActivityDtos.ActivityPageResponse getActivityForUser(Long userId, ActivityAction actionFilter, int page, int size) {
        int safePage = Math.max(0, page);
        int safeSize = Math.min(Math.max(1, size), 100);
        PageRequest pageable = PageRequest.of(safePage, safeSize);

        Page<ActivityLog> result = actionFilter != null
                ? activityLogRepository.findByUserIdAndActionOrderByCreatedAtDesc(userId, actionFilter, pageable)
                : activityLogRepository.findByUserIdOrderByCreatedAtDesc(userId, pageable);

        List<ActivityDtos.ActivityLogResponse> items = result.getContent().stream()
                .map(this::toResponse)
                .toList();

        return new ActivityDtos.ActivityPageResponse(
                items,
                result.getNumber(),
                result.getSize(),
                result.getTotalElements(),
                result.getTotalPages()
        );
    }

    @Transactional(readOnly = true)
    public List<ActivityDtos.ActivityLogResponse> getRecentActivity(Long userId) {
        return activityLogRepository.findTop10ByUserIdOrderByCreatedAtDesc(userId)
                .stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<ActivityDtos.ActivityLogResponse> getDocumentActivity(Long userId, Long documentId) {
        return activityLogRepository.findByDocumentIdAndUserIdOrderByCreatedAtDesc(documentId, userId)
                .stream()
                .map(this::toResponse)
                .toList();
    }

    public ActivityDtos.ActivityLogResponse toResponse(ActivityLog log) {
        return new ActivityDtos.ActivityLogResponse(
                log.getId(),
                log.getAction(),
                log.getDocumentId(),
                log.getDocumentName(),
                log.getFolderId(),
                log.getDetails(),
                log.getIpAddress(),
                log.getCreatedAt()
        );
    }
}
