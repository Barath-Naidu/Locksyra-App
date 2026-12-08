package secure_vault.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import secure_vault.dto.DocumentDtos;
import secure_vault.security.SecurityUtil;
import secure_vault.service.DocumentService;

@RestController
@RequestMapping("/api/dashboard")
@RequiredArgsConstructor
public class DashboardController {

    private final DocumentService documentService;

    @GetMapping
    public ResponseEntity<DocumentDtos.DashboardResponse> getDashboard() {
        return ResponseEntity.ok(documentService.getDashboard(SecurityUtil.getCurrentUserId()));
    }
}
