package secure_vault;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;
import secure_vault.entity.Role;
import secure_vault.entity.User;
import secure_vault.exception.BadRequestException;
import secure_vault.exception.TooManyRequestsException;
import secure_vault.repository.DocumentRepository;
import secure_vault.repository.DocumentShareRepository;
import secure_vault.repository.FolderRepository;
import secure_vault.repository.UserRepository;
import secure_vault.security.JwtService;
import secure_vault.security.RateLimitService;
import secure_vault.service.ActivityLogService;
import secure_vault.service.DocumentService;
import secure_vault.storage.S3StorageService;
import secure_vault.storage.StorageService;
import secure_vault.util.TotpUtil;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.ServerSideEncryption;
import tools.jackson.databind.ObjectMapper;

import java.nio.charset.StandardCharsets;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ServiceUnitTest {

    @Mock
    private DocumentRepository documentRepository;
    @Mock
    private FolderRepository folderRepository;
    @Mock
    private DocumentShareRepository documentShareRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private StorageService storageService;
    @Mock
    private ActivityLogService activityLogService;

    @Test
    void jwtServiceGeneratesValidAccessAndRejectsExpiredOrTamperedTokens() {
        ObjectMapper mapper = new ObjectMapper();
        JwtService jwtService = new JwtService("UnitTestSecretKeyLongEnoughForHmacSha256Signing123456", 900_000L, mapper);
        User user = User.builder().id(42L).email("u@locksyra.app").fullName("Test").role(Role.USER).build();

        String access = jwtService.generateAccessToken(user);
        assertThat(jwtService.isValidAccessToken(access)).isTrue();
        assertThat(jwtService.extractUserId(access)).isEqualTo(42L);

        // Tampered token rejected
        String tampered = access.substring(0, access.length() - 4) + "abcd";
        assertThat(jwtService.isValidAccessToken(tampered)).isFalse();

        // MFA token cannot be used as access token
        String mfa = jwtService.generateMfaPendingToken(user);
        assertThat(jwtService.isValidAccessToken(mfa)).isFalse();
        assertThat(jwtService.extractUserIdFromMfaToken(mfa)).isEqualTo(42L);

        // Expired token rejected
        JwtService shortLived = new JwtService("UnitTestSecretKeyLongEnoughForHmacSha256Signing123456", -1000L, mapper);
        String expired = shortLived.generateAccessToken(user);
        assertThat(shortLived.isValidAccessToken(expired)).isFalse();
    }

    @Test
    void totpUtilGeneratesAndVerifiesCodes() {
        String secret = TotpUtil.generateSecret();
        String uri = TotpUtil.buildOtpAuthUri("Locksyra", "user@locksyra.app", secret);
        assertThat(uri).contains("otpauth://totp/").contains("Locksyra").contains(secret);

        String code = String.format("%06d", TotpUtil.generateCurrentCode(secret));
        assertThat(TotpUtil.verifyCode(secret, code)).isTrue();
        assertThat(TotpUtil.verifyCode(secret, "000000".equals(code) ? "111111" : "000000")).isFalse();
        assertThat(TotpUtil.verifyCode(secret, "abc")).isFalse();
    }

    @Test
    void rateLimitServiceBlocksAfterThreshold() {
        RateLimitService limiter = new RateLimitService();
        limiter.checkLimit("ip:1", 2, 60);
        limiter.checkLimit("ip:1", 2, 60);
        assertThatThrownBy(() -> limiter.checkLimit("ip:1", 2, 60))
                .isInstanceOf(TooManyRequestsException.class);
    }

    @Test
    void documentServiceEnforcesStorageQuotaBeforeStoring() {
        DocumentService docService = new DocumentService(
                documentRepository, folderRepository, documentShareRepository,
                userRepository, storageService, activityLogService);
        // Set maxFileSizeBytes via reflection since @Value isn't injected in pure unit test
        org.springframework.test.util.ReflectionTestUtils.setField(docService, "maxFileSizeBytes", 10_000_000L);

        User fullUser = User.builder()
                .id(7L)
                .email("quota@locksyra.app")
                .fullName("Quota User")
                .storageQuotaBytes(10L)
                .storageUsedBytes(8L)
                .build();
        when(userRepository.findById(7L)).thenReturn(Optional.of(fullUser));

        MockMultipartFile file = new MockMultipartFile(
                "file", "note.txt", "text/plain", "Hello Locksyra!".getBytes(StandardCharsets.UTF_8));

        assertThatThrownBy(() -> docService.uploadDocument(7L, file, null, null, null))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("quota");
        verifyNoInteractions(storageService);
    }

    @Test
    void s3StorageServiceUploadsWithAes256AndNoAclAndSupportsCustomEndpoint() {
        S3StorageService configured = new S3StorageService(
                "ap-south-1",
                "locksyra-private",
                "test-key",
                "test-secret",
                "https://demo.storage.supabase.co/storage/v1/s3",
                true
        );
        configured.init();
        S3Client builtClient = (S3Client) ReflectionTestUtils.getField(configured, "s3Client");
        assertThat(builtClient).isNotNull();
        assertThat(builtClient.serviceClientConfiguration().endpointOverride())
                .hasValue(java.net.URI.create("https://demo.storage.supabase.co/storage/v1/s3"));
        assertThat(configured.getProviderName()).isEqualTo("S3");

        S3Client mockS3 = mock(S3Client.class);
        ReflectionTestUtils.setField(configured, "s3Client", mockS3);

        configured.store("users/1/doc.pdf", "%PDF-1.7".getBytes(StandardCharsets.US_ASCII), "application/pdf");

        ArgumentCaptor<PutObjectRequest> captor = ArgumentCaptor.forClass(PutObjectRequest.class);
        verify(mockS3).putObject(captor.capture(), any(RequestBody.class));
        PutObjectRequest req = captor.getValue();
        assertThat(req.bucket()).isEqualTo("locksyra-private");
        assertThat(req.key()).isEqualTo("users/1/doc.pdf");
        assertThat(req.serverSideEncryption()).isEqualTo(ServerSideEncryption.AES256);
        assertThat(req.acl()).isNull();
    }
}
