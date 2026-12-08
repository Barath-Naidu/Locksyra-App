package secure_vault.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import secure_vault.entity.Folder;

import java.util.List;
import java.util.Optional;

public interface FolderRepository extends JpaRepository<Folder, Long> {

    @Query("SELECT f FROM Folder f LEFT JOIN FETCH f.parent WHERE f.owner.id = :ownerId ORDER BY f.name ASC")
    List<Folder> findByOwnerIdOrderByNameAsc(@Param("ownerId") Long ownerId);

    @Query("SELECT f FROM Folder f LEFT JOIN FETCH f.parent WHERE f.owner.id = :ownerId AND f.parent IS NULL ORDER BY f.name ASC")
    List<Folder> findByOwnerIdAndParentIsNullOrderByNameAsc(@Param("ownerId") Long ownerId);

    @Query("SELECT f FROM Folder f LEFT JOIN FETCH f.parent WHERE f.owner.id = :ownerId AND f.parent.id = :parentId ORDER BY f.name ASC")
    List<Folder> findByOwnerIdAndParentIdOrderByNameAsc(@Param("ownerId") Long ownerId, @Param("parentId") Long parentId);

    @Query("SELECT f.parent.id, COUNT(f) FROM Folder f WHERE f.owner.id = :ownerId AND f.parent IS NOT NULL GROUP BY f.parent.id")
    List<Object[]> countSubfoldersGroupedByParent(@Param("ownerId") Long ownerId);

    Optional<Folder> findByIdAndOwnerId(Long id, Long ownerId);
    boolean existsByOwnerIdAndParentIsNullAndNameIgnoreCase(Long ownerId, String name);
    boolean existsByOwnerIdAndParentIdAndNameIgnoreCase(Long ownerId, Long parentId, String name);
    long countByOwnerId(Long ownerId);
}
