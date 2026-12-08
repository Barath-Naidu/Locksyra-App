package secure_vault.repository;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import secure_vault.entity.ActivityAction;
import secure_vault.entity.ActivityLog;

import java.util.List;

public interface ActivityLogRepository extends JpaRepository<ActivityLog, Long> {
    Page<ActivityLog> findByUserIdOrderByCreatedAtDesc(Long userId, Pageable pageable);
    Page<ActivityLog> findByUserIdAndActionOrderByCreatedAtDesc(Long userId, ActivityAction action, Pageable pageable);
    List<ActivityLog> findTop10ByUserIdOrderByCreatedAtDesc(Long userId);
    List<ActivityLog> findByDocumentIdAndUserIdOrderByCreatedAtDesc(Long documentId, Long userId);
}
