package secure_vault.controller;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import secure_vault.dto.ActivityDtos;
import secure_vault.dto.AuthDtos;
import secure_vault.dto.DocumentDtos;
import secure_vault.entity.Document;
import secure_vault.security.SecurityUtil;
import secure_vault.service.ActivityLogService;
import secure_vault.service.DocumentService;

import java.nio.charset.StandardCharsets;
import java.util.List;

@RestController
@RequestMapping("/api/documents")
@RequiredArgsConstructor
public class DocumentController {

    private final DocumentService documentService;
    private final ActivityLogService activityLogService;

    @PostMapping(value = "/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<DocumentDtos.DocumentResponse> uploadDocument(
            @RequestPart("file") MultipartFile file,
            @RequestParam(required = false) Long folderId,
            @RequestParam(required = false) String description,
            HttpServletRequest httpReq) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(documentService.uploadDocument(SecurityUtil.getCurrentUserId(), file, folderId, description, httpReq));
    }

    @GetMapping
    public ResponseEntity<DocumentDtos.DocumentPageResponse> listDocuments(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) Long folderId,
            @RequestParam(defaultValue = "false") boolean rootOnly,
            @RequestParam(required = false) String type,
            @RequestParam(required = false) Boolean starred,
            @RequestParam(defaultValue = "date") String sortBy,
            @RequestParam(defaultValue = "desc") String sortDir,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(documentService.listDocuments(
                SecurityUtil.getCurrentUserId(), q, folderId, rootOnly, type, starred, sortBy, sortDir, page, size));
    }

    @GetMapping("/{id}")
    public ResponseEntity<DocumentDtos.DocumentResponse> getDocument(@PathVariable Long id) {
        return ResponseEntity.ok(documentService.getDocumentDetails(SecurityUtil.getCurrentUserId(), id));
    }

    @GetMapping("/{id}/activity")
    public ResponseEntity<List<ActivityDtos.ActivityLogResponse>> getDocumentActivity(@PathVariable Long id) {
        Long userId = SecurityUtil.getCurrentUserId();
        documentService.getOwnedDocument(userId, id);
        return ResponseEntity.ok(activityLogService.getDocumentActivity(userId, id));
    }

    @GetMapping("/{id}/download")
    public ResponseEntity<Resource> downloadDocument(@PathVariable Long id, HttpServletRequest httpReq) {
        DocumentService.LoadedDocumentContent loaded = documentService.loadForDownload(
                SecurityUtil.getCurrentUserId(), id, httpReq);
        return buildFileResponse(loaded.document(), loaded.resource(), true);
    }

    @GetMapping("/{id}/preview")
    public ResponseEntity<Resource> previewDocument(@PathVariable Long id, HttpServletRequest httpReq) {
        DocumentService.LoadedDocumentContent loaded = documentService.loadForPreview(
                SecurityUtil.getCurrentUserId(), id, httpReq);
        return buildFileResponse(loaded.document(), loaded.resource(), false);
    }

    @PatchMapping("/{id}/rename")
    public ResponseEntity<DocumentDtos.DocumentResponse> renameDocument(
            @PathVariable Long id,
            @Valid @RequestBody DocumentDtos.RenameDocumentRequest request,
            HttpServletRequest httpReq) {
        return ResponseEntity.ok(documentService.renameDocument(SecurityUtil.getCurrentUserId(), id, request, httpReq));
    }

    @PatchMapping("/{id}/move")
    public ResponseEntity<DocumentDtos.DocumentResponse> moveDocument(
            @PathVariable Long id,
            @RequestBody DocumentDtos.MoveDocumentRequest request,
            HttpServletRequest httpReq) {
        return ResponseEntity.ok(documentService.moveDocument(SecurityUtil.getCurrentUserId(), id, request, httpReq));
    }

    @PatchMapping("/{id}/star")
    public ResponseEntity<DocumentDtos.DocumentResponse> toggleStar(@PathVariable Long id, HttpServletRequest httpReq) {
        return ResponseEntity.ok(documentService.toggleStar(SecurityUtil.getCurrentUserId(), id, httpReq));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<AuthDtos.MessageResponse> deleteDocument(@PathVariable Long id, HttpServletRequest httpReq) {
        documentService.deleteDocument(SecurityUtil.getCurrentUserId(), id, httpReq);
        return ResponseEntity.ok(new AuthDtos.MessageResponse("Document deleted successfully."));
    }

    public static ResponseEntity<Resource> buildFileResponse(Document doc, Resource resource, boolean attachment) {
        ContentDisposition disposition = (attachment ? ContentDisposition.attachment() : ContentDisposition.inline())
                .filename(doc.getDisplayName(), StandardCharsets.UTF_8)
                .build();

        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(doc.getMimeType()))
                .contentLength(doc.getSizeBytes())
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .header("X-Content-Type-Options", "nosniff")
                .body(resource);
    }
}
