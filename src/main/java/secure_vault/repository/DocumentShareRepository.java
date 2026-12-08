package secure_vault.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import secure_vault.entity.DocumentShare;
import secure_vault.entity.ShareType;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface DocumentShareRepository extends JpaRepository<DocumentShare, Long> {
    Optional<DocumentShare> findByShareToken(String shareToken);
    Optional<DocumentShare> findByIdAndSharedById(Long id, Long sharedByUserId);

    @Query("SELECT s FROM DocumentShare s JOIN FETCH s.document d JOIN FETCH s.sharedBy LEFT JOIN FETCH s.sharedWith WHERE s.document.id = :documentId AND s.revoked = false ORDER BY s.createdAt DESC")
    List<DocumentShare> findByDocumentIdAndRevokedFalseOrderByCreatedAtDesc(@Param("documentId") Long documentId);

    @Query("SELECT s FROM DocumentShare s JOIN FETCH s.document d JOIN FETCH s.sharedBy LEFT JOIN FETCH s.sharedWith WHERE s.sharedBy.id = :sharedByUserId ORDER BY s.createdAt DESC")
    List<DocumentShare> findBySharedByIdOrderByCreatedAtDesc(@Param("sharedByUserId") Long sharedByUserId);

    @Query("SELECT COUNT(s) FROM DocumentShare s WHERE s.sharedBy.id = :userId AND s.revoked = false AND (s.expiresAt IS NULL OR s.expiresAt > :now)")
    long countActiveSharesByOwner(@Param("userId") Long userId, @Param("now") Instant now);

    @Query("SELECT s FROM DocumentShare s JOIN FETCH s.document d JOIN FETCH s.sharedBy WHERE s.sharedWith.id = :userId AND s.revoked = false ORDER BY s.createdAt DESC")
    List<DocumentShare> findActiveSharesForUser(@Param("userId") Long userId);

    Optional<DocumentShare> findFirstByDocumentIdAndSharedWithIdAndShareTypeAndRevokedFalse(
            Long documentId, Long sharedWithUserId, ShareType shareType);

    void deleteByDocumentId(Long documentId);
}
