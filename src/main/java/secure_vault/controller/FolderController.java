package secure_vault.controller;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import secure_vault.dto.AuthDtos;
import secure_vault.dto.FolderDtos;
import secure_vault.security.SecurityUtil;
import secure_vault.service.FolderService;

import java.util.List;

@RestController
@RequestMapping("/api/folders")
@RequiredArgsConstructor
public class FolderController {

    private final FolderService folderService;

    @GetMapping
    public ResponseEntity<List<FolderDtos.FolderResponse>> listFolders(
            @RequestParam(required = false) Long parentId,
            @RequestParam(defaultValue = "false") boolean rootOnly) {
        return ResponseEntity.ok(folderService.listFolders(SecurityUtil.getCurrentUserId(), parentId, rootOnly));
    }

    @GetMapping("/{id}")
    public ResponseEntity<FolderDtos.FolderResponse> getFolder(@PathVariable Long id) {
        return ResponseEntity.ok(folderService.getFolder(SecurityUtil.getCurrentUserId(), id));
    }

    @PostMapping
    public ResponseEntity<FolderDtos.FolderResponse> createFolder(
            @Valid @RequestBody FolderDtos.CreateFolderRequest request,
            HttpServletRequest httpReq) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(folderService.createFolder(SecurityUtil.getCurrentUserId(), request, httpReq));
    }

    @PutMapping("/{id}")
    public ResponseEntity<FolderDtos.FolderResponse> renameFolder(
            @PathVariable Long id,
            @Valid @RequestBody FolderDtos.RenameFolderRequest request,
            HttpServletRequest httpReq) {
        return ResponseEntity.ok(folderService.renameFolder(SecurityUtil.getCurrentUserId(), id, request, httpReq));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<AuthDtos.MessageResponse> deleteFolder(
            @PathVariable Long id,
            @RequestParam(defaultValue = "false") boolean force,
            HttpServletRequest httpReq) {
        folderService.deleteFolder(SecurityUtil.getCurrentUserId(), id, force, httpReq);
        return ResponseEntity.ok(new AuthDtos.MessageResponse("Folder deleted successfully."));
    }
}
