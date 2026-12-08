package secure_vault.service;

import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.InputStreamResource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import secure_vault.dto.ShareDtos;
import secure_vault.entity.*;
import secure_vault.exception.BadRequestException;
import secure_vault.exception.ForbiddenException;
import secure_vault.exception.ResourceNotFoundException;
import secure_vault.repository.DocumentRepository;
import secure_vault.repository.DocumentShareRepository;
import secure_vault.repository.UserRepository;
import secure_vault.security.RateLimitService;
import secure_vault.storage.StorageService;
import secure_vault.util.ClientMetadataUtil;
import secure_vault.util.HashUtil;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Locale;

@Service
@RequiredArgsConstructor
public class ShareService {

    private final DocumentShareRepository shareRepository;
    private final DocumentRepository documentRepository;
    private final UserRepository userRepository;
    private final StorageService storageService;
    private final ActivityLogService activityLogService;
    private final RateLimitService rateLimitService;

    public record PublicShareContent(Document document, DocumentShare share, InputStreamResource resource) {}

    @Transactional
    public ShareDtos.ShareResponse shareWithUser(Long userId, ShareDtos.CreateUserShareRequest req, HttpServletRequest httpReq) {
        Document doc = documentRepository.findByIdAndOwnerId(req.documentId(), userId)
                .orElseThrow(() -> new ResourceNotFoundException("Document not found."));
        User owner = doc.getOwner();

        String recipientEmail = req.recipientEmail().trim().toLowerCase(Locale.ROOT);
        if (owner.getEmail().equalsIgnoreCase(recipientEmail)) {
            throw new BadRequestException("You cannot share a document with yourself.");
        }

        User recipient = userRepository.findByEmailIgnoreCase(recipientEmail)
                .orElseThrow(() -> new ResourceNotFoundException("No registered user found with email '" + recipientEmail + "'."));

        Instant expiresAt = req.expiresInHours() != null
                ? Instant.now().plus(req.expiresInHours(), ChronoUnit.HOURS)
                : null;

        DocumentShare share = shareRepository
                .findFirstByDocumentIdAndSharedWithIdAndShareTypeAndRevokedFalse(doc.getId(), recipient.getId(), ShareType.USER)
                .map(existing -> {
                    existing.setPermission(req.permission());
                    existing.setExpiresAt(expiresAt);
                    return existing;
                })
                .orElseGet(() -> DocumentShare.builder()
                        .document(doc)
                        .sharedBy(owner)
                        .sharedWith(recipient)
                        .shareType(ShareType.USER)
                        .permission(req.permission())
                        .expiresAt(expiresAt)
                        .revoked(false)
                        .build());

        DocumentShare saved = shareRepository.save(share);
        activityLogService.log(owner, ActivityAction.DOCUMENT_SHARED, doc.getId(), doc.getDisplayName(),
                doc.getFolder() != null ? doc.getFolder().getId() : null,
                "Shared '" + doc.getDisplayName() + "' with " + recipient.getEmail() + " (" + req.permission() + ")",
                httpReq);

        return toResponse(saved);
    }

    @Transactional
    public ShareDtos.ShareResponse createExpiringLink(Long userId, ShareDtos.CreateLinkShareRequest req, HttpServletRequest httpReq) {
        Document doc = documentRepository.findByIdAndOwnerId(req.documentId(), userId)
                .orElseThrow(() -> new ResourceNotFoundException("Document not found."));
        User owner = doc.getOwner();

        int hours = req.expiresInHours() != null ? req.expiresInHours() : 168;
        Instant expiresAt = Instant.now().plus(hours, ChronoUnit.HOURS);

        DocumentShare share = DocumentShare.builder()
                .document(doc)
                .sharedBy(owner)
                .shareType(ShareType.LINK)
                .shareToken(HashUtil.generateSecureToken(32))
                .permission(req.permission())
                .expiresAt(expiresAt)
                .revoked(false)
                .build();

        DocumentShare saved = shareRepository.save(share);
        activityLogService.log(owner, ActivityAction.DOCUMENT_SHARED, doc.getId(), doc.getDisplayName(),
                doc.getFolder() != null ? doc.getFolder().getId() : null,
                "Created expiring share link for '" + doc.getDisplayName() + "' (" + req.permission() + ", expires in " + hours + "h)",
                httpReq);

        return toResponse(saved);
    }

    @Transactional(readOnly = true)
    public List<ShareDtos.ShareResponse> listDocumentShares(Long userId, Long documentId) {
        documentRepository.findByIdAndOwnerId(documentId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Document not found."));
        return shareRepository.findByDocumentIdAndRevokedFalseOrderByCreatedAtDesc(documentId)
                .stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<ShareDtos.ShareResponse> listSentShares(Long userId) {
        return shareRepository.findBySharedByIdOrderByCreatedAtDesc(userId)
                .stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<ShareDtos.ShareResponse> listReceivedShares(Long userId) {
        return shareRepository.findActiveSharesForUser(userId)
                .stream()
                .filter(DocumentShare::isActive)
                .map(this::toResponse)
                .toList();
    }

    @Transactional
    public void revokeShare(Long userId, Long shareId, HttpServletRequest httpReq) {
        DocumentShare share = shareRepository.findByIdAndSharedById(shareId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Share record not found."));
        share.setRevoked(true);
        shareRepository.save(share);

        Document doc = share.getDocument();
        activityLogService.log(share.getSharedBy(), ActivityAction.SHARE_REVOKED, doc.getId(), doc.getDisplayName(),
                null, "Revoked share access for '" + doc.getDisplayName() + "'", httpReq);
    }

    @Transactional(readOnly = true)
    public ShareDtos.PublicShareInfoResponse getPublicShareInfo(String token, HttpServletRequest httpReq) {
        rateLimitService.checkLimit("pubshare:" + ClientMetadataUtil.extractIp(httpReq), 30, 60);
        DocumentShare share = getActiveLinkShare(token);
        Document doc = share.getDocument();
        return new ShareDtos.PublicShareInfoResponse(
                doc.getDisplayName(),
                doc.getExtension(),
                doc.getMimeType(),
                doc.getSizeBytes(),
                share.getSharedBy().getFullName(),
                share.getPermission(),
                DocumentService.isPreviewable(doc.getExtension()),
                share.getExpiresAt()
        );
    }

    @Transactional
    public PublicShareContent loadPublicShareContent(String token, boolean asDownload, HttpServletRequest httpReq) {
        rateLimitService.checkLimit("pubshare-dl:" + ClientMetadataUtil.extractIp(httpReq), 30, 60);
        DocumentShare share = getActiveLinkShare(token);
        Document doc = share.getDocument();

        if (asDownload && share.getPermission() != SharePermission.DOWNLOAD) {
            throw new ForbiddenException("This share link allows viewing only. Downloads are disabled.");
        }
        if (!asDownload && !DocumentService.isPreviewable(doc.getExtension())) {
            throw new BadRequestException("Inline preview is not supported for '." + doc.getExtension() + "' files.");
        }

        share.setAccessCount(share.getAccessCount() + 1);
        share.setLastAccessedAt(Instant.now());
        shareRepository.save(share);

        activityLogService.log(share.getSharedBy(), ActivityAction.SHARE_ACCESSED, doc.getId(), doc.getDisplayName(),
                null, "Shared link " + (asDownload ? "downloaded" : "previewed"), httpReq);

        return new PublicShareContent(doc, share, new InputStreamResource(storageService.load(doc.getStorageKey())));
    }

    private DocumentShare getActiveLinkShare(String token) {
        DocumentShare share = shareRepository.findByShareToken(token)
                .orElseThrow(() -> new ResourceNotFoundException("Share link not found."));
        if (share.getShareType() != ShareType.LINK) {
            throw new ResourceNotFoundException("Share link not found.");
        }
        if (share.isRevoked()) {
            throw new ForbiddenException("This share link has been revoked.");
        }
        if (share.isExpired()) {
            throw new ForbiddenException("This share link has expired.");
        }
        return share;
    }

    private ShareDtos.ShareResponse toResponse(DocumentShare share) {
        Document doc = share.getDocument();
        return new ShareDtos.ShareResponse(
                share.getId(),
                doc.getId(),
                doc.getDisplayName(),
                doc.getExtension(),
                doc.getMimeType(),
                doc.getSizeBytes(),
                share.getSharedBy().getFullName(),
                share.getSharedBy().getEmail(),
                share.getSharedWith() != null ? share.getSharedWith().getFullName() : null,
                share.getSharedWith() != null ? share.getSharedWith().getEmail() : null,
                share.getShareType(),
                share.getPermission(),
                share.getShareToken(),
                share.getExpiresAt(),
                share.isRevoked(),
                share.isExpired(),
                share.isActive(),
                share.getAccessCount(),
                share.getLastAccessedAt(),
                share.getCreatedAt()
        );
    }
}
