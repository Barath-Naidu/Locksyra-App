package secure_vault.repository;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import secure_vault.entity.Document;

import java.util.List;
import java.util.Optional;

public interface DocumentRepository extends JpaRepository<Document, Long>, JpaSpecificationExecutor<Document> {
    Optional<Document> findByIdAndOwnerId(Long id, Long ownerId);
    List<Document> findByOwnerIdAndFolderId(Long ownerId, Long folderId);
    Page<Document> findByOwnerId(Long ownerId, Pageable pageable);
    long countByOwnerId(Long ownerId);
    long countByOwnerIdAndFolderId(Long ownerId, Long folderId);

    @Query("SELECT d.folder.id, COUNT(d) FROM Document d WHERE d.owner.id = :ownerId AND d.folder IS NOT NULL GROUP BY d.folder.id")
    List<Object[]> countDocumentsGroupedByFolder(@Param("ownerId") Long ownerId);

    @Query("SELECT COALESCE(SUM(d.sizeBytes), 0) FROM Document d WHERE d.owner.id = :ownerId")
    long sumSizeBytesByOwnerId(@Param("ownerId") Long ownerId);

    @Query("SELECT d FROM Document d LEFT JOIN FETCH d.folder WHERE d.owner.id = :ownerId ORDER BY d.createdAt DESC")
    List<Document> findRecentByOwnerId(@Param("ownerId") Long ownerId, Pageable pageable);
}
