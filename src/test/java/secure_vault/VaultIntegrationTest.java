package secure_vault;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import secure_vault.entity.DocumentShare;
import secure_vault.entity.EmailVerification;
import secure_vault.repository.DocumentShareRepository;
import secure_vault.repository.EmailVerificationRepository;
import secure_vault.repository.UserRepository;
import secure_vault.security.RateLimitService;
import secure_vault.util.HashUtil;
import secure_vault.util.TotpUtil;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class VaultIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private RateLimitService rateLimitService;

    @Autowired
    private DocumentShareRepository documentShareRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private EmailVerificationRepository emailVerificationRepository;

    @BeforeEach
    void resetLimits() {
        rateLimitService.reset();
    }

    @Test
    void homeEndpointIsPreserved() throws Exception {
        mockMvc.perform(get("/"))
                .andExpect(status().isOk())
                .andExpect(content().string("Welcome to Locksyra — Your Documents. Your Control. Your Security."));
    }

    @Test
    void healthEndpointReturnsUpWithoutAuthentication() throws Exception {
        mockMvc.perform(get("/api/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"))
                .andExpect(jsonPath("$.service").value("locksyra"));

        mockMvc.perform(head("/api/health"))
                .andExpect(status().isOk());
    }

    @Test
    void unauthorizedRequestsAreRejectedWith401() throws Exception {
        mockMvc.perform(get("/api/dashboard"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/documents"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void completeAuthFoldersDocumentsIsolationAndSharingWorkflow() throws Exception {
        // 1. Register Alice
        String aliceEmail = "alice_" + System.nanoTime() + "@vault.test";
        MvcResult aliceReg = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "fullName", "Alice Mercer",
                                "email", aliceEmail,
                                "password", "VaultPass123"
                        ))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.refreshToken").isNotEmpty())
                .andReturn();

        JsonNode aliceAuth = objectMapper.readTree(aliceReg.getResponse().getContentAsString());
        String aliceToken = aliceAuth.get("accessToken").asText();
        String aliceRefresh = aliceAuth.get("refreshToken").asText();

        // 2. Duplicate email rejection
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "fullName", "Alice Clone",
                                "email", aliceEmail,
                                "password", "VaultPass123"
                        ))))
                .andExpect(status().isConflict());

        // 3. Invalid password rejection
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", aliceEmail,
                                "password", "WrongPass999"
                        ))))
                .andExpect(status().isUnauthorized());

        // 4. Refresh token rotation & logout revocation
        MvcResult refreshRes = mockMvc.perform(post("/api/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("refreshToken", aliceRefresh))))
                .andExpect(status().isOk())
                .andReturn();
        String aliceRefresh2 = objectMapper.readTree(refreshRes.getResponse().getContentAsString())
                .get("refreshToken").asText();
        assertThat(aliceRefresh2).isNotEqualTo(aliceRefresh);

        // Old refresh token is now invalid
        mockMvc.perform(post("/api/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("refreshToken", aliceRefresh))))
                .andExpect(status().isUnauthorized());

        // 5. Register Bob for isolation & sharing tests
        String bobEmail = "bob_" + System.nanoTime() + "@vault.test";
        MvcResult bobReg = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "fullName", "Bob Vance",
                                "email", bobEmail,
                                "password", "VaultPass123"
                        ))))
                .andExpect(status().isCreated())
                .andReturn();
        String bobToken = objectMapper.readTree(bobReg.getResponse().getContentAsString())
                .get("accessToken").asText();

        // 6. Folder CRUD by Alice
        MvcResult folderRes = mockMvc.perform(post("/api/folders")
                        .header("Authorization", "Bearer " + aliceToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("name", "Tax 2026", "color", "#2563eb"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("Tax 2026"))
                .andReturn();
        long folderId = objectMapper.readTree(folderRes.getResponse().getContentAsString()).get("id").asLong();

        // 7. Reject spoofed file upload
        MockMultipartFile fakePdf = new MockMultipartFile(
                "file", "bad.pdf", "application/pdf", new byte[]{0x4D, 0x5A, 0x01, 0x02});
        mockMvc.perform(multipart("/api/documents/upload")
                        .file(fakePdf)
                        .header("Authorization", "Bearer " + aliceToken))
                .andExpect(status().isBadRequest());

        // 8. Upload valid PDF into folder
        byte[] pdfContent = "%PDF-1.7\n1 0 obj\n<<>>\nendobj\ntrailer\n<<>>\n%%EOF".getBytes(StandardCharsets.US_ASCII);
        MockMultipartFile validPdf = new MockMultipartFile("file", "tax-return.pdf", "application/pdf", pdfContent);
        MvcResult docRes = mockMvc.perform(multipart("/api/documents/upload")
                        .file(validPdf)
                        .param("folderId", String.valueOf(folderId))
                        .param("description", "Annual filing")
                        .header("Authorization", "Bearer " + aliceToken))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.displayName").value("tax-return.pdf"))
                .andExpect(jsonPath("$.previewable").value(true))
                .andReturn();
        long docId = objectMapper.readTree(docRes.getResponse().getContentAsString()).get("id").asLong();

        // 9. Verify Dashboard reflects real data
        mockMvc.perform(get("/api/dashboard")
                        .header("Authorization", "Bearer " + aliceToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalDocuments").value(1))
                .andExpect(jsonPath("$.totalFolders").value(1))
                .andExpect(jsonPath("$.storageUsedBytes").value(pdfContent.length));

        // 10. Download by Alice succeeds with exact bytes
        MvcResult dlRes = mockMvc.perform(get("/api/documents/" + docId + "/download")
                        .header("Authorization", "Bearer " + aliceToken))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(dlRes.getResponse().getContentAsByteArray()).isEqualTo(pdfContent);

        // 11. User-to-user isolation: Bob cannot view, download, or delete Alice's document
        mockMvc.perform(get("/api/documents/" + docId)
                        .header("Authorization", "Bearer " + bobToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/documents/" + docId)
                        .header("Authorization", "Bearer " + bobToken))
                .andExpect(status().isNotFound());

        // 12. Alice shares with Bob as VIEW-only -> Bob can preview, CANNOT download
        MvcResult shareUserRes = mockMvc.perform(post("/api/shares/user")
                        .header("Authorization", "Bearer " + aliceToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "documentId", docId,
                                "recipientEmail", bobEmail,
                                "permission", "VIEW"
                        ))))
                .andExpect(status().isCreated())
                .andReturn();
        long userShareId = objectMapper.readTree(shareUserRes.getResponse().getContentAsString()).get("id").asLong();

        mockMvc.perform(get("/api/documents/" + docId + "/preview")
                        .header("Authorization", "Bearer " + bobToken))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/documents/" + docId + "/download")
                        .header("Authorization", "Bearer " + bobToken))
                .andExpect(status().isForbidden());

        // Revoke Bob's share -> Bob loses preview access too
        mockMvc.perform(delete("/api/shares/" + userShareId)
                        .header("Authorization", "Bearer " + aliceToken))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/documents/" + docId + "/preview")
                        .header("Authorization", "Bearer " + bobToken))
                .andExpect(status().isForbidden());

        // 13. Expiring public link share (DOWNLOAD) + expiry enforcement
        MvcResult linkRes = mockMvc.perform(post("/api/shares/link")
                        .header("Authorization", "Bearer " + aliceToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "documentId", docId,
                                "permission", "DOWNLOAD",
                                "expiresInHours", 24
                        ))))
                .andExpect(status().isCreated())
                .andReturn();
        String linkToken = objectMapper.readTree(linkRes.getResponse().getContentAsString()).get("shareToken").asText();

        mockMvc.perform(get("/api/shares/public/" + linkToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.documentName").value("tax-return.pdf"));

        mockMvc.perform(get("/api/shares/public/" + linkToken + "/download"))
                .andExpect(status().isOk());

        // Force expiration in DB and verify rejection
        DocumentShare savedLink = documentShareRepository.findByShareToken(linkToken).orElseThrow();
        savedLink.setExpiresAt(Instant.now().minusSeconds(60));
        documentShareRepository.save(savedLink);

        mockMvc.perform(get("/api/shares/public/" + linkToken))
                .andExpect(status().isForbidden());

        // 14. Two-Factor Authentication (TOTP) flow for Alice
        MvcResult totpSetup = mockMvc.perform(post("/api/users/me/2fa/setup")
                        .header("Authorization", "Bearer " + aliceToken))
                .andExpect(status().isOk())
                .andReturn();
        String secret = objectMapper.readTree(totpSetup.getResponse().getContentAsString()).get("secret").asText();
        String code = String.format("%06d", TotpUtil.generateCurrentCode(secret));

        mockMvc.perform(post("/api/users/me/2fa/enable")
                        .header("Authorization", "Bearer " + aliceToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("code", code))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.twoFactorEnabled").value(true));

        MvcResult mfaLogin = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", aliceEmail,
                                "password", "VaultPass123"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.requiresTwoFactor").value(true))
                .andReturn();
        String mfaToken = objectMapper.readTree(mfaLogin.getResponse().getContentAsString()).get("mfaToken").asText();

        String code2 = String.format("%06d", TotpUtil.generateCurrentCode(secret));
        mockMvc.perform(post("/api/auth/2fa/verify-login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("mfaToken", mfaToken, "code", code2))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty());

        // 15. Delete document & verify quota reclaimed
        mockMvc.perform(delete("/api/documents/" + docId)
                        .header("Authorization", "Bearer " + aliceToken))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/dashboard")
                        .header("Authorization", "Bearer " + aliceToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalDocuments").value(0))
                .andExpect(jsonPath("$.storageUsedBytes").value(0));
    }

    @Test
    void validationSecurityAndDocumentOperationsAreEnforced() throws Exception {
        // Weak password & invalid email rejected
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "fullName", "Bad Input",
                                "email", "not-an-email",
                                "password", "weak"
                        ))))
                .andExpect(status().isBadRequest());

        // Tampered JWT rejected with 401
        mockMvc.perform(get("/api/documents")
                        .header("Authorization", "Bearer invalid.jwt.token"))
                .andExpect(status().isUnauthorized());

        // Register user
        String email = "ops_" + System.nanoTime() + "@locksyra.app";
        MvcResult reg = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "fullName", "Ops Tester",
                                "email", email,
                                "password", "VaultPass123"
                        ))))
                .andExpect(status().isCreated())
                .andReturn();
        String token = objectMapper.readTree(reg.getResponse().getContentAsString()).get("accessToken").asText();

        // Verify email verification flow (including idempotent second call)
        var opsUser = userRepository.findByEmailIgnoreCase(email).orElseThrow();
        String rawVerifyToken = "test-verify-token-" + System.nanoTime();
        emailVerificationRepository.save(EmailVerification.builder()
                .user(opsUser)
                .tokenHash(HashUtil.sha256Hex(rawVerifyToken))
                .expiresAt(Instant.now().plusSeconds(3600))
                .used(false)
                .build());

        mockMvc.perform(post("/api/auth/verify-email")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("token", rawVerifyToken))))
                .andExpect(status().isOk());

        // Idempotent duplicate call succeeds cleanly
        mockMvc.perform(post("/api/auth/verify-email")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("token", rawVerifyToken))))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/users/me")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.emailVerified").value(true));

        // Active sessions endpoint returns current session
        mockMvc.perform(get("/api/users/me/sessions")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").isNumber());

        // Create two folders and upload two documents
        MvcResult f1 = mockMvc.perform(post("/api/folders")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("name", "Inbox"))))
                .andExpect(status().isCreated())
                .andReturn();
        long folder1Id = objectMapper.readTree(f1.getResponse().getContentAsString()).get("id").asLong();

        MockMultipartFile txt1 = new MockMultipartFile(
                "file", "alpha-notes.txt", "text/plain", "Alpha note content".getBytes(StandardCharsets.UTF_8));
        MvcResult d1 = mockMvc.perform(multipart("/api/documents/upload")
                        .file(txt1)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isCreated())
                .andReturn();
        long doc1Id = objectMapper.readTree(d1.getResponse().getContentAsString()).get("id").asLong();

        // Rename & Move document
        mockMvc.perform(patch("/api/documents/" + doc1Id + "/rename")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "displayName", "beta-notes.txt",
                                "description", "Updated note"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.displayName").value("beta-notes.txt"));

        mockMvc.perform(patch("/api/documents/" + doc1Id + "/move")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("folderId", folder1Id))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.folderId").value(folder1Id));

        // Search & Sort documents
        mockMvc.perform(get("/api/documents")
                        .param("q", "beta")
                        .param("type", "text")
                        .param("sortBy", "name")
                        .param("sortDir", "asc")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1));

        // Rate limit on repeated bad login attempts returns 429
        for (int i = 0; i < 10; i++) {
            mockMvc.perform(post("/api/auth/login")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of("email", email, "password", "Wrong123"))))
                    .andExpect(status().isUnauthorized());
        }
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("email", email, "password", "Wrong123"))))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists("Retry-After"));
    }
}
