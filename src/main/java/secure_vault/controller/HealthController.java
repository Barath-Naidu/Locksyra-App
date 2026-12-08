package secure_vault.controller;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.Map;

@RestController
@RequestMapping("/api")
public class HealthController {

    @Value("${app.storage.provider:local}")
    private String storageProvider;

    @Value("${app.auth.google-client-id:}")
    private String googleClientId;

    @GetMapping("/health")
    public ResponseEntity<Map<String, Object>> health() {
        return ResponseEntity.ok(Map.of(
                "status", "UP",
                "service", "locksyra",
                "storageProvider", storageProvider,
                "googleOAuthEnabled", googleClientId != null && !googleClientId.isBlank(),
                "timestamp", Instant.now().toString()
        ));
    }
}
