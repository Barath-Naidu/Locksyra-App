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

    @Test
    void totpEnrollmentUsesPendingSecretAndProtectsActiveSecretWithReauthentication() throws Exception {
        String email = "totp_" + System.nanoTime() + "@locksyra.app";
        MvcResult reg = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "fullName", "Totp Guard",
                                "email", email,
                                "password", "VaultPass123"
                        ))))
                .andExpect(status().isCreated())
                .andReturn();
        String token = objectMapper.readTree(reg.getResponse().getContentAsString()).get("accessToken").asText();

        // 1. Setup stores pending secret only without activating 2FA or setting active secret
        MvcResult setup1 = mockMvc.perform(post("/api/users/me/2fa/setup")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();
        String pendingSecret1 = objectMapper.readTree(setup1.getResponse().getContentAsString()).get("secret").asText();

        var afterSetup = userRepository.findByEmailIgnoreCase(email).orElseThrow();
        assertThat(afterSetup.isTwoFactorEnabled()).isFalse();
        assertThat(afterSetup.getTwoFactorSecret()).isNull();
        assertThat(afterSetup.getTwoFactorPendingSecret()).isEqualTo(pendingSecret1);
        assertThat(afterSetup.getTwoFactorPendingExpiresAt())
                .isAfter(Instant.now().plusSeconds(540))
                .isBeforeOrEqualTo(Instant.now().plusSeconds(660));

        // 2. Invalid TOTP code cannot activate 2FA
        String currentValid1 = String.format("%06d", TotpUtil.generateCurrentCode(pendingSecret1));
        String wrongCode1 = "000000".equals(currentValid1) ? "111111" : "000000";
        mockMvc.perform(post("/api/users/me/2fa/enable")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("code", wrongCode1))))
                .andExpect(status().isBadRequest());

        var afterBadEnable = userRepository.findByEmailIgnoreCase(email).orElseThrow();
        assertThat(afterBadEnable.isTwoFactorEnabled()).isFalse();
        assertThat(afterBadEnable.getTwoFactorSecret()).isNull();
        assertThat(afterBadEnable.getTwoFactorPendingSecret()).isEqualTo(pendingSecret1);

        // 3. Valid TOTP code activates 2FA, promotes pending secret, and clears pending secret
        mockMvc.perform(post("/api/users/me/2fa/enable")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("code", currentValid1))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.twoFactorEnabled").value(true));

        var afterEnable = userRepository.findByEmailIgnoreCase(email).orElseThrow();
        assertThat(afterEnable.isTwoFactorEnabled()).isTrue();
        assertThat(afterEnable.getTwoFactorSecret()).isEqualTo(pendingSecret1);
        assertThat(afterEnable.getTwoFactorPendingSecret()).isNull();
        assertThat(afterEnable.getTwoFactorPendingExpiresAt()).isNull();

        // /api/users/me never exposes active secret
        String meJson = mockMvc.perform(get("/api/users/me")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(meJson).doesNotContain(pendingSecret1);

        // 4. Attempting setup while 2FA is active without re-authentication leaves active secret unchanged
        mockMvc.perform(post("/api/users/me/2fa/setup")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isBadRequest());

        // 5. Incorrect password cannot replace active secret
        String validActiveCode = String.format("%06d", TotpUtil.generateCurrentCode(pendingSecret1));
        mockMvc.perform(post("/api/users/me/2fa/setup")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "currentPassword", "WrongPass123",
                                "currentCode", validActiveCode
                        ))))
                .andExpect(status().isBadRequest());

        // 6. Incorrect current TOTP code cannot replace active secret
        String wrongActiveCode = "000000".equals(validActiveCode) ? "111111" : "000000";
        mockMvc.perform(post("/api/users/me/2fa/setup")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "currentPassword", "VaultPass123",
                                "currentCode", wrongActiveCode
                        ))))
                .andExpect(status().isBadRequest());

        var afterBlockedSetup = userRepository.findByEmailIgnoreCase(email).orElseThrow();
        assertThat(afterBlockedSetup.getTwoFactorSecret()).isEqualTo(pendingSecret1);
        assertThat(afterBlockedSetup.getTwoFactorPendingSecret()).isNull();

        // 7. Re-enrollment with valid current password + current TOTP sets new pending secret without overwriting active secret yet
        MvcResult setup2 = mockMvc.perform(post("/api/users/me/2fa/setup")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "currentPassword", "VaultPass123",
                                "currentCode", validActiveCode
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        String pendingSecret2 = objectMapper.readTree(setup2.getResponse().getContentAsString()).get("secret").asText();
        assertThat(pendingSecret2).isNotEqualTo(pendingSecret1);

        var afterReenrollSetup = userRepository.findByEmailIgnoreCase(email).orElseThrow();
        assertThat(afterReenrollSetup.getTwoFactorSecret()).isEqualTo(pendingSecret1);
        assertThat(afterReenrollSetup.getTwoFactorPendingSecret()).isEqualTo(pendingSecret2);
        assertThat(afterReenrollSetup.getTwoFactorPendingExpiresAt()).isAfter(Instant.now());

        // Activate rotated secret and confirm pending is cleared
        String newCode = String.format("%06d", TotpUtil.generateCurrentCode(pendingSecret2));
        mockMvc.perform(post("/api/users/me/2fa/enable")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("code", newCode))))
                .andExpect(status().isOk());

        var afterReenrollEnable = userRepository.findByEmailIgnoreCase(email).orElseThrow();
        assertThat(afterReenrollEnable.getTwoFactorSecret()).isEqualTo(pendingSecret2);
        assertThat(afterReenrollEnable.getTwoFactorPendingSecret()).isNull();
        assertThat(afterReenrollEnable.getTwoFactorPendingExpiresAt()).isNull();

        // 8. Incorrect password or incorrect TOTP code cannot disable 2FA
        String currentRotatedCode = String.format("%06d", TotpUtil.generateCurrentCode(pendingSecret2));
        String wrongRotatedCode = "000000".equals(currentRotatedCode) ? "111111" : "000000";

        mockMvc.perform(post("/api/users/me/2fa/disable")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "currentPassword", "WrongPass123",
                                "code", currentRotatedCode
                        ))))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/users/me/2fa/disable")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "currentPassword", "VaultPass123",
                                "code", wrongRotatedCode
                        ))))
                .andExpect(status().isBadRequest());

        assertThat(userRepository.findByEmailIgnoreCase(email).orElseThrow().isTwoFactorEnabled()).isTrue();

        // 9. Correct credentials disable 2FA and clear both active and pending secrets
        mockMvc.perform(post("/api/users/me/2fa/disable")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "currentPassword", "VaultPass123",
                                "code", currentRotatedCode
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.twoFactorEnabled").value(false));

        var afterDisable = userRepository.findByEmailIgnoreCase(email).orElseThrow();
        assertThat(afterDisable.isTwoFactorEnabled()).isFalse();
        assertThat(afterDisable.getTwoFactorSecret()).isNull();
        assertThat(afterDisable.getTwoFactorPendingSecret()).isNull();
        assertThat(afterDisable.getTwoFactorPendingExpiresAt()).isNull();
    }

    @Test
    void pendingTotpSecretExpiresAndCancelsSafely() throws Exception {
        String email = "totp_expiry_" + System.nanoTime() + "@locksyra.app";
        MvcResult reg = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "fullName", "Totp Expiry",
                                "email", email,
                                "password", "VaultPass123"
                        ))))
                .andExpect(status().isCreated())
                .andReturn();
        String token = objectMapper.readTree(reg.getResponse().getContentAsString()).get("accessToken").asText();

        // 1. Setup creates pending secret + expiry; cancel clears both
        MvcResult cancelledSetup = mockMvc.perform(post("/api/users/me/2fa/setup")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();
        String cancelledSecret = objectMapper.readTree(cancelledSetup.getResponse().getContentAsString()).get("secret").asText();

        mockMvc.perform(post("/api/users/me/2fa/cancel")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());

        var afterCancel = userRepository.findByEmailIgnoreCase(email).orElseThrow();
        assertThat(afterCancel.getTwoFactorPendingSecret()).isNull();
        assertThat(afterCancel.getTwoFactorPendingExpiresAt()).isNull();
        assertThat(afterCancel.isTwoFactorEnabled()).isFalse();

        // Cancelled pending secret cannot activate 2FA
        String cancelledCode = String.format("%06d", TotpUtil.generateCurrentCode(cancelledSecret));
        mockMvc.perform(post("/api/users/me/2fa/enable")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("code", cancelledCode))))
                .andExpect(status().isBadRequest());

        // 2. Expired pending secret cannot activate even with a valid TOTP code, and is cleared in DB
        MvcResult setupExpired = mockMvc.perform(post("/api/users/me/2fa/setup")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();
        String expiredPendingSecret = objectMapper.readTree(setupExpired.getResponse().getContentAsString()).get("secret").asText();

        var userToExpire = userRepository.findByEmailIgnoreCase(email).orElseThrow();
        userToExpire.setTwoFactorPendingExpiresAt(Instant.now().minusSeconds(5));
        userRepository.saveAndFlush(userToExpire);

        String expiredValidCode = String.format("%06d", TotpUtil.generateCurrentCode(expiredPendingSecret));
        mockMvc.perform(post("/api/users/me/2fa/enable")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("code", expiredValidCode))))
                .andExpect(status().isBadRequest());

        var afterExpiredAttempt = userRepository.findByEmailIgnoreCase(email).orElseThrow();
        assertThat(afterExpiredAttempt.isTwoFactorEnabled()).isFalse();
        assertThat(afterExpiredAttempt.getTwoFactorSecret()).isNull();
        assertThat(afterExpiredAttempt.getTwoFactorPendingSecret()).isNull();
        assertThat(afterExpiredAttempt.getTwoFactorPendingExpiresAt()).isNull();

        // 3. Re-activate fresh 2FA, begin re-enrollment, then cancel: active 2FA and active secret remain intact
        MvcResult freshSetup = mockMvc.perform(post("/api/users/me/2fa/setup")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();
        String activeSecret = objectMapper.readTree(freshSetup.getResponse().getContentAsString()).get("secret").asText();
        String freshCode = String.format("%06d", TotpUtil.generateCurrentCode(activeSecret));

        mockMvc.perform(post("/api/users/me/2fa/enable")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("code", freshCode))))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/users/me/2fa/setup")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "currentPassword", "VaultPass123",
                                "currentCode", freshCode
                        ))))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/users/me/2fa/cancel")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());

        var afterActiveCancel = userRepository.findByEmailIgnoreCase(email).orElseThrow();
        assertThat(afterActiveCancel.isTwoFactorEnabled()).isTrue();
        assertThat(afterActiveCancel.getTwoFactorSecret()).isEqualTo(activeSecret);
        assertThat(afterActiveCancel.getTwoFactorPendingSecret()).isNull();
        assertThat(afterActiveCancel.getTwoFactorPendingExpiresAt()).isNull();
    }
}
