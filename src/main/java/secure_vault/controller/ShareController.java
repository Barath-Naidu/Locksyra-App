package secure_vault.controller;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import secure_vault.dto.AuthDtos;
import secure_vault.dto.ShareDtos;
import secure_vault.security.SecurityUtil;
import secure_vault.service.ShareService;

import java.util.List;

@RestController
@RequestMapping("/api/shares")
@RequiredArgsConstructor
public class ShareController {

    private final ShareService shareService;

    @PostMapping("/user")
    public ResponseEntity<ShareDtos.ShareResponse> shareWithUser(
            @Valid @RequestBody ShareDtos.CreateUserShareRequest request,
            HttpServletRequest httpReq) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(shareService.shareWithUser(SecurityUtil.getCurrentUserId(), request, httpReq));
    }

    @PostMapping("/link")
    public ResponseEntity<ShareDtos.ShareResponse> createLinkShare(
            @Valid @RequestBody ShareDtos.CreateLinkShareRequest request,
            HttpServletRequest httpReq) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(shareService.createExpiringLink(SecurityUtil.getCurrentUserId(), request, httpReq));
    }

    @GetMapping("/document/{documentId}")
    public ResponseEntity<List<ShareDtos.ShareResponse>> listDocumentShares(@PathVariable Long documentId) {
        return ResponseEntity.ok(shareService.listDocumentShares(SecurityUtil.getCurrentUserId(), documentId));
    }

    @GetMapping("/sent")
    public ResponseEntity<List<ShareDtos.ShareResponse>> listSentShares() {
        return ResponseEntity.ok(shareService.listSentShares(SecurityUtil.getCurrentUserId()));
    }

    @GetMapping("/received")
    public ResponseEntity<List<ShareDtos.ShareResponse>> listReceivedShares() {
        return ResponseEntity.ok(shareService.listReceivedShares(SecurityUtil.getCurrentUserId()));
    }

    @DeleteMapping("/{shareId}")
    public ResponseEntity<AuthDtos.MessageResponse> revokeShare(
            @PathVariable Long shareId,
            HttpServletRequest httpReq) {
        shareService.revokeShare(SecurityUtil.getCurrentUserId(), shareId, httpReq);
        return ResponseEntity.ok(new AuthDtos.MessageResponse("Share access revoked."));
    }

    @GetMapping("/public/{token}")
    public ResponseEntity<ShareDtos.PublicShareInfoResponse> getPublicShareInfo(
            @PathVariable String token,
            HttpServletRequest httpReq) {
        return ResponseEntity.ok(shareService.getPublicShareInfo(token, httpReq));
    }

    @GetMapping("/public/{token}/preview")
    public ResponseEntity<Resource> previewPublicShare(
            @PathVariable String token,
            HttpServletRequest httpReq) {
        ShareService.PublicShareContent loaded = shareService.loadPublicShareContent(token, false, httpReq);
        return DocumentController.buildFileResponse(loaded.document(), loaded.resource(), false);
    }

    @GetMapping("/public/{token}/download")
    public ResponseEntity<Resource> downloadPublicShare(
            @PathVariable String token,
            HttpServletRequest httpReq) {
        ShareService.PublicShareContent loaded = shareService.loadPublicShareContent(token, true, httpReq);
        return DocumentController.buildFileResponse(loaded.document(), loaded.resource(), true);
    }
}
