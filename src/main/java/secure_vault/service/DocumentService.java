package secure_vault.service;

import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Predicate;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.InputStreamResource;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import secure_vault.dto.DocumentDtos;
import secure_vault.entity.*;
import secure_vault.exception.BadRequestException;
import secure_vault.exception.ForbiddenException;
import secure_vault.exception.ResourceNotFoundException;
import secure_vault.repository.DocumentRepository;
import secure_vault.repository.DocumentShareRepository;
import secure_vault.repository.FolderRepository;
import secure_vault.repository.UserRepository;
import secure_vault.storage.StorageService;
import secure_vault.util.FileValidationUtil;
import secure_vault.util.HashUtil;

import java.io.IOException;
import java.util.*;

@Service
@RequiredArgsConstructor
public class DocumentService {

    private static final Set<String> PREVIEWABLE_EXTENSIONS = Set.of("pdf", "jpg", "jpeg", "png", "txt");

    private final DocumentRepository documentRepository;
    private final FolderRepository folderRepository;
    private final DocumentShareRepository documentShareRepository;
    private final UserRepository userRepository;
    private final StorageService storageService;
    private final ActivityLogService activityLogService;

    @Value("${app.storage.max-file-size-bytes:26214400}")
    private long maxFileSizeBytes;

    public record LoadedDocumentContent(Document document, InputStreamResource resource) {}

    @Transactional
    public DocumentDtos.DocumentResponse uploadDocument(
            Long userId,
            MultipartFile file,
            Long folderId,
            String description,
            HttpServletRequest httpReq) {
        User owner = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found."));

        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException e) {
            throw new BadRequestException("Could not read uploaded file.");
        }

        FileValidationUtil.ValidatedFile validated = FileValidationUtil.validate(
                file.getOriginalFilename(),
                file.getContentType(),
                bytes,
                maxFileSizeBytes
        );

        if (owner.getStorageUsedBytes() + bytes.length > owner.getStorageQuotaBytes()) {
            throw new BadRequestException("Storage quota exceeded. Please delete unused files or free space.");
        }

        Folder folder = null;
        if (folderId != null) {
            folder = folderRepository.findByIdAndOwnerId(folderId, userId)
                    .orElseThrow(() -> new ResourceNotFoundException("Target folder not found."));
        }

        String storageKey = "users/" + userId + "/" + UUID.randomUUID() + "." + validated.extension();
        String checksum = HashUtil.sha256Hex(bytes);

        storageService.store(storageKey, bytes, validated.canonicalMimeType());

        Document doc = Document.builder()
                .owner(owner)
                .folder(folder)
                .originalFilename(validated.sanitizedFilename())
                .displayName(validated.sanitizedFilename())
                .storageKey(storageKey)
                .storageProvider(storageService.getProviderName())
                .mimeType(validated.canonicalMimeType())
                .extension(validated.extension())
                .sizeBytes(bytes.length)
                .sha256Checksum(checksum)
                .description(description != null && !description.isBlank() ? description.trim() : null)
                .starred(false)
                .build();

        Document saved = documentRepository.save(doc);
        owner.setStorageUsedBytes(owner.getStorageUsedBytes() + bytes.length);
        userRepository.save(owner);

        activityLogService.log(owner, ActivityAction.DOCUMENT_UPLOADED, saved.getId(), saved.getDisplayName(),
                folder != null ? folder.getId() : null,
                "Uploaded " + saved.getDisplayName() + " (" + saved.getSizeBytes() + " bytes)", httpReq);

        return toResponse(saved);
    }

    @Transactional(readOnly = true)
    public DocumentDtos.DocumentPageResponse listDocuments(
            Long userId,
            String query,
            Long folderId,
            boolean rootOnly,
            String typeFilter,
            Boolean starred,
            String sortBy,
            String sortDir,
            int page,
            int size) {

        int safePage = Math.max(0, page);
        int safeSize = Math.min(Math.max(1, size), 100);

        String sortField = switch (sortBy != null ? sortBy.toLowerCase(Locale.ROOT) : "date") {
            case "name" -> "displayName";
            case "size" -> "sizeBytes";
            default -> "createdAt";
        };
        Sort.Direction direction = "asc".equalsIgnoreCase(sortDir) ? Sort.Direction.ASC : Sort.Direction.DESC;
        PageRequest pageable = PageRequest.of(safePage, safeSize, Sort.by(direction, sortField));

        if (folderId != null) {
            folderRepository.findByIdAndOwnerId(folderId, userId)
                    .orElseThrow(() -> new ResourceNotFoundException("Folder not found."));
        }

        Specification<Document> spec = (root, cq, cb) -> {
            if (cq != null && cq.getResultType() != Long.class && cq.getResultType() != long.class) {
                root.fetch("folder", JoinType.LEFT);
            }
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("owner").get("id"), userId));

            if (folderId != null) {
                predicates.add(cb.equal(root.get("folder").get("id"), folderId));
            } else if (rootOnly) {
                predicates.add(cb.isNull(root.get("folder")));
            }

            if (Boolean.TRUE.equals(starred)) {
                predicates.add(cb.isTrue(root.get("starred")));
            }

            if (query != null && !query.isBlank()) {
                String pattern = "%" + query.trim().toLowerCase(Locale.ROOT) + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("displayName")), pattern),
                        cb.like(cb.lower(root.get("originalFilename")), pattern),
                        cb.like(cb.lower(cb.coalesce(root.get("description"), "")), pattern)
                ));
            }

            if (typeFilter != null && !typeFilter.isBlank() && !"all".equalsIgnoreCase(typeFilter)) {
                String tf = typeFilter.trim().toLowerCase(Locale.ROOT);
                switch (tf) {
                    case "image", "images" -> predicates.add(root.get("extension").in(List.of("jpg", "jpeg", "png")));
                    case "office" -> predicates.add(root.get("extension").in(List.of("doc", "docx", "xls", "xlsx", "ppt", "pptx")));
                    case "word" -> predicates.add(root.get("extension").in(List.of("doc", "docx")));
                    case "excel" -> predicates.add(root.get("extension").in(List.of("xls", "xlsx")));
                    case "powerpoint" -> predicates.add(root.get("extension").in(List.of("ppt", "pptx")));
                    case "text" -> predicates.add(cb.equal(root.get("extension"), "txt"));
                    default -> predicates.add(cb.equal(root.get("extension"), tf));
                }
            }

            return cb.and(predicates.toArray(new Predicate[0]));
        };

        Page<Document> result = documentRepository.findAll(spec, pageable);
        List<DocumentDtos.DocumentResponse> items = result.getContent().stream().map(this::toResponse).toList();
        return new DocumentDtos.DocumentPageResponse(
                items,
                result.getNumber(),
                result.getSize(),
                result.getTotalElements(),
                result.getTotalPages()
        );
    }

    @Transactional(readOnly = true)
    public DocumentDtos.DocumentResponse getDocumentDetails(Long userId, Long documentId) {
        Document doc = getAccessibleDocument(userId, documentId, false);
        return toResponse(doc);
    }

    @Transactional
    public LoadedDocumentContent loadForDownload(Long userId, Long documentId, HttpServletRequest httpReq) {
        Document doc = getAccessibleDocument(userId, documentId, true);
        User actor = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found."));

        ActivityAction action = doc.getOwner().getId().equals(userId)
                ? ActivityAction.DOCUMENT_DOWNLOADED
                : ActivityAction.SHARE_ACCESSED;
        activityLogService.log(actor, action, doc.getId(), doc.getDisplayName(),
                doc.getFolder() != null ? doc.getFolder().getId() : null,
                "Downloaded " + doc.getDisplayName(), httpReq);

        return new LoadedDocumentContent(doc, new InputStreamResource(storageService.load(doc.getStorageKey())));
    }

    @Transactional
    public LoadedDocumentContent loadForPreview(Long userId, Long documentId, HttpServletRequest httpReq) {
        Document doc = getAccessibleDocument(userId, documentId, false);
        if (!isPreviewable(doc.getExtension())) {
            throw new BadRequestException("Inline preview is not supported for '." + doc.getExtension() + "' files. Please download to view.");
        }
        User actor = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found."));

        ActivityAction action = doc.getOwner().getId().equals(userId)
                ? ActivityAction.DOCUMENT_PREVIEWED
                : ActivityAction.SHARE_ACCESSED;
        activityLogService.log(actor, action, doc.getId(), doc.getDisplayName(),
                doc.getFolder() != null ? doc.getFolder().getId() : null,
                "Previewed " + doc.getDisplayName(), httpReq);

        return new LoadedDocumentContent(doc, new InputStreamResource(storageService.load(doc.getStorageKey())));
    }

    @Transactional
    public DocumentDtos.DocumentResponse renameDocument(
            Long userId, Long documentId, DocumentDtos.RenameDocumentRequest req, HttpServletRequest httpReq) {
        Document doc = getOwnedDocument(userId, documentId);
        String oldName = doc.getDisplayName();
        String newName = FileValidationUtil.sanitizeFilename(req.displayName());
        doc.setDisplayName(newName);
        if (req.description() != null) {
            doc.setDescription(req.description().isBlank() ? null : req.description().trim());
        }
        Document saved = documentRepository.save(doc);

        activityLogService.log(doc.getOwner(), ActivityAction.DOCUMENT_RENAMED, saved.getId(), saved.getDisplayName(),
                saved.getFolder() != null ? saved.getFolder().getId() : null,
                "Renamed '" + oldName + "' to '" + saved.getDisplayName() + "'", httpReq);
        return toResponse(saved);
    }

    @Transactional
    public DocumentDtos.DocumentResponse moveDocument(
            Long userId, Long documentId, DocumentDtos.MoveDocumentRequest req, HttpServletRequest httpReq) {
        Document doc = getOwnedDocument(userId, documentId);
        Folder targetFolder = null;
        if (req.folderId() != null) {
            targetFolder = folderRepository.findByIdAndOwnerId(req.folderId(), userId)
                    .orElseThrow(() -> new ResourceNotFoundException("Target folder not found."));
        }
        doc.setFolder(targetFolder);
        Document saved = documentRepository.save(doc);

        String targetName = targetFolder != null ? targetFolder.getName() : "Root Vault";
        activityLogService.log(doc.getOwner(), ActivityAction.DOCUMENT_MOVED, saved.getId(), saved.getDisplayName(),
                targetFolder != null ? targetFolder.getId() : null,
                "Moved '" + saved.getDisplayName() + "' to " + targetName, httpReq);
        return toResponse(saved);
    }

    @Transactional
    public DocumentDtos.DocumentResponse toggleStar(Long userId, Long documentId, HttpServletRequest httpReq) {
        Document doc = getOwnedDocument(userId, documentId);
        doc.setStarred(!doc.isStarred());
        Document saved = documentRepository.save(doc);

        activityLogService.log(doc.getOwner(), ActivityAction.DOCUMENT_STARRED, saved.getId(), saved.getDisplayName(),
                saved.getFolder() != null ? saved.getFolder().getId() : null,
                (saved.isStarred() ? "Starred " : "Unstarred ") + saved.getDisplayName(), httpReq);
        return toResponse(saved);
    }

    @Transactional
    public void deleteDocument(Long userId, Long documentId, HttpServletRequest httpReq) {
        Document doc = getOwnedDocument(userId, documentId);
        User owner = doc.getOwner();
        String name = doc.getDisplayName();
        long size = doc.getSizeBytes();
        Long folderId = doc.getFolder() != null ? doc.getFolder().getId() : null;
        String storageKey = doc.getStorageKey();

        documentShareRepository.deleteByDocumentId(doc.getId());
        documentRepository.delete(doc);

        owner.setStorageUsedBytes(Math.max(0L, owner.getStorageUsedBytes() - size));
        userRepository.save(owner);
        storageService.delete(storageKey);

        activityLogService.log(owner, ActivityAction.DOCUMENT_DELETED, documentId, name, folderId,
                "Deleted " + name, httpReq);
    }

    @Transactional(readOnly = true)
    public DocumentDtos.DashboardResponse getDashboard(Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found."));

        long totalDocs = documentRepository.countByOwnerId(userId);
        long totalFolders = folderRepository.countByOwnerId(userId);
        long activeShares = documentShareRepository.countActiveSharesByOwner(userId, java.time.Instant.now());

        List<DocumentDtos.DocumentResponse> recentDocs = documentRepository
                .findRecentByOwnerId(userId, PageRequest.of(0, 6))
                .stream()
                .map(this::toResponse)
                .toList();

        return new DocumentDtos.DashboardResponse(
                totalDocs,
                totalFolders,
                activeShares,
                user.getStorageUsedBytes(),
                user.getStorageQuotaBytes(),
                recentDocs,
                activityLogService.getRecentActivity(userId)
        );
    }

    public Document getOwnedDocument(Long userId, Long documentId) {
        return documentRepository.findByIdAndOwnerId(documentId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Document not found."));
    }

    public Document getAccessibleDocument(Long userId, Long documentId, boolean requireDownload) {
        Optional<Document> owned = documentRepository.findByIdAndOwnerId(documentId, userId);
        if (owned.isPresent()) {
            return owned.get();
        }

        DocumentShare share = documentShareRepository
                .findFirstByDocumentIdAndSharedWithIdAndShareTypeAndRevokedFalse(documentId, userId, ShareType.USER)
                .orElseThrow(() -> new ForbiddenException("You do not have access to this document."));

        if (!share.isActive()) {
            throw new ForbiddenException("This shared document access has expired or been revoked.");
        }
        if (requireDownload && share.getPermission() != SharePermission.DOWNLOAD) {
            throw new ForbiddenException("This document is shared as view-only. Download is not permitted.");
        }
        return share.getDocument();
    }

    public static boolean isPreviewable(String extension) {
        return extension != null && PREVIEWABLE_EXTENSIONS.contains(extension.toLowerCase(Locale.ROOT));
    }

    public DocumentDtos.DocumentResponse toResponse(Document doc) {
        return new DocumentDtos.DocumentResponse(
                doc.getId(),
                doc.getOriginalFilename(),
                doc.getDisplayName(),
                doc.getMimeType(),
                doc.getExtension(),
                doc.getSizeBytes(),
                doc.getSha256Checksum(),
                doc.getDescription(),
                doc.isStarred(),
                isPreviewable(doc.getExtension()),
                doc.getFolder() != null ? doc.getFolder().getId() : null,
                doc.getFolder() != null ? doc.getFolder().getName() : null,
                doc.getStorageProvider(),
                doc.getCreatedAt(),
                doc.getUpdatedAt()
        );
    }
}
