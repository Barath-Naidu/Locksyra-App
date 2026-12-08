package secure_vault.service;

import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import secure_vault.dto.FolderDtos;
import secure_vault.entity.ActivityAction;
import secure_vault.entity.Document;
import secure_vault.entity.Folder;
import secure_vault.entity.User;
import secure_vault.exception.BadRequestException;
import secure_vault.exception.ConflictException;
import secure_vault.exception.ResourceNotFoundException;
import secure_vault.repository.DocumentRepository;
import secure_vault.repository.DocumentShareRepository;
import secure_vault.repository.FolderRepository;
import secure_vault.repository.UserRepository;
import secure_vault.storage.StorageService;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class FolderService {

    private final FolderRepository folderRepository;
    private final DocumentRepository documentRepository;
    private final DocumentShareRepository documentShareRepository;
    private final UserRepository userRepository;
    private final StorageService storageService;
    private final ActivityLogService activityLogService;

    @Transactional(readOnly = true)
    public List<FolderDtos.FolderResponse> listFolders(Long userId, Long parentId, boolean rootOnly) {
        List<Folder> folders;
        if (parentId != null) {
            getOwnedFolder(userId, parentId);
            folders = folderRepository.findByOwnerIdAndParentIdOrderByNameAsc(userId, parentId);
        } else if (rootOnly) {
            folders = folderRepository.findByOwnerIdAndParentIsNullOrderByNameAsc(userId);
        } else {
            folders = folderRepository.findByOwnerIdOrderByNameAsc(userId);
        }
        if (folders.isEmpty()) {
            return List.of();
        }
        Map<Long, Long> docCounts = toCountMap(documentRepository.countDocumentsGroupedByFolder(userId));
        Map<Long, Long> subCounts = toCountMap(folderRepository.countSubfoldersGroupedByParent(userId));
        return folders.stream()
                .map(f -> toResponse(f, docCounts.getOrDefault(f.getId(), 0L), subCounts.getOrDefault(f.getId(), 0L)))
                .toList();
    }

    @Transactional(readOnly = true)
    public FolderDtos.FolderResponse getFolder(Long userId, Long folderId) {
        Folder folder = getOwnedFolder(userId, folderId);
        return toResponse(userId, folder);
    }

    @Transactional
    public FolderDtos.FolderResponse createFolder(Long userId, FolderDtos.CreateFolderRequest req, HttpServletRequest httpReq) {
        User owner = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found."));

        String cleanName = req.name().trim();
        Folder parent = null;
        if (req.parentId() != null) {
            parent = getOwnedFolder(userId, req.parentId());
            if (folderRepository.existsByOwnerIdAndParentIdAndNameIgnoreCase(userId, parent.getId(), cleanName)) {
                throw new ConflictException("A folder named '" + cleanName + "' already exists here.");
            }
        } else {
            if (folderRepository.existsByOwnerIdAndParentIsNullAndNameIgnoreCase(userId, cleanName)) {
                throw new ConflictException("A root folder named '" + cleanName + "' already exists.");
            }
        }

        Folder folder = Folder.builder()
                .name(cleanName)
                .owner(owner)
                .parent(parent)
                .color(req.color() != null && !req.color().isBlank() ? req.color().trim() : "#3b82f6")
                .build();

        Folder saved = folderRepository.save(folder);
        activityLogService.log(owner, ActivityAction.FOLDER_CREATED, null, null, saved.getId(),
                "Created folder '" + saved.getName() + "'", httpReq);
        return toResponse(userId, saved);
    }

    @Transactional
    public FolderDtos.FolderResponse renameFolder(Long userId, Long folderId, FolderDtos.RenameFolderRequest req, HttpServletRequest httpReq) {
        Folder folder = getOwnedFolder(userId, folderId);
        String cleanName = req.name().trim();

        if (!folder.getName().equalsIgnoreCase(cleanName)) {
            boolean duplicate = folder.getParent() != null
                    ? folderRepository.existsByOwnerIdAndParentIdAndNameIgnoreCase(userId, folder.getParent().getId(), cleanName)
                    : folderRepository.existsByOwnerIdAndParentIsNullAndNameIgnoreCase(userId, cleanName);
            if (duplicate) {
                throw new ConflictException("Another folder with name '" + cleanName + "' already exists in this location.");
            }
        }

        String oldName = folder.getName();
        folder.setName(cleanName);
        if (req.color() != null && !req.color().isBlank()) {
            folder.setColor(req.color().trim());
        }
        Folder saved = folderRepository.save(folder);

        activityLogService.log(folder.getOwner(), ActivityAction.FOLDER_RENAMED, null, null, saved.getId(),
                "Renamed folder '" + oldName + "' to '" + saved.getName() + "'", httpReq);
        return toResponse(userId, saved);
    }

    @Transactional
    public void deleteFolder(Long userId, Long folderId, boolean force, HttpServletRequest httpReq) {
        Folder folder = getOwnedFolder(userId, folderId);
        List<Folder> subfolders = folderRepository.findByOwnerIdAndParentIdOrderByNameAsc(userId, folderId);
        List<Document> docs = documentRepository.findByOwnerIdAndFolderId(userId, folderId);

        if (!force && (!subfolders.isEmpty() || !docs.isEmpty())) {
            throw new BadRequestException("Folder is not empty. Move or delete its contents first, or confirm recursive deletion.");
        }

        User owner = folder.getOwner();
        String folderName = folder.getName();
        long reclaimedBytes = deleteFolderRecursively(userId, folder);
        if (reclaimedBytes > 0) {
            owner.setStorageUsedBytes(Math.max(0L, owner.getStorageUsedBytes() - reclaimedBytes));
            userRepository.save(owner);
        }

        activityLogService.log(owner, ActivityAction.FOLDER_DELETED, null, null, folderId,
                "Deleted folder '" + folderName + "'", httpReq);
    }

    private long deleteFolderRecursively(Long userId, Folder folder) {
        long freedBytes = 0L;
        List<Folder> children = folderRepository.findByOwnerIdAndParentIdOrderByNameAsc(userId, folder.getId());
        for (Folder child : children) {
            freedBytes += deleteFolderRecursively(userId, child);
        }

        List<Document> docs = documentRepository.findByOwnerIdAndFolderId(userId, folder.getId());
        for (Document doc : docs) {
            freedBytes += doc.getSizeBytes();
            documentShareRepository.deleteByDocumentId(doc.getId());
            documentRepository.delete(doc);
            storageService.delete(doc.getStorageKey());
        }

        folderRepository.delete(folder);
        return freedBytes;
    }

    public Folder getOwnedFolder(Long userId, Long folderId) {
        return folderRepository.findByIdAndOwnerId(folderId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Folder not found."));
    }

    public FolderDtos.FolderResponse toResponse(Long userId, Folder folder) {
        long docCount = documentRepository.countByOwnerIdAndFolderId(userId, folder.getId());
        long subCount = folderRepository.findByOwnerIdAndParentIdOrderByNameAsc(userId, folder.getId()).size();
        return toResponse(folder, docCount, subCount);
    }

    private FolderDtos.FolderResponse toResponse(Folder folder, long docCount, long subCount) {
        return new FolderDtos.FolderResponse(
                folder.getId(),
                folder.getName(),
                folder.getParent() != null ? folder.getParent().getId() : null,
                folder.getParent() != null ? folder.getParent().getName() : null,
                folder.getColor(),
                docCount,
                subCount,
                folder.getCreatedAt(),
                folder.getUpdatedAt()
        );
    }

    private static Map<Long, Long> toCountMap(List<Object[]> rows) {
        Map<Long, Long> map = new HashMap<>();
        for (Object[] row : rows) {
            if (row[0] != null && row[1] != null) {
                map.put(((Number) row[0]).longValue(), ((Number) row[1]).longValue());
            }
        }
        return map;
    }
}
