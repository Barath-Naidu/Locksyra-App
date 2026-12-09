package secure_vault;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import secure_vault.dto.AuthDtos;
import secure_vault.entity.Role;
import secure_vault.entity.User;
import secure_vault.exception.BadRequestException;
import secure_vault.exception.ConflictException;
import secure_vault.exception.StorageException;
import secure_vault.exception.TooManyRequestsException;
import secure_vault.repository.DocumentRepository;
import secure_vault.repository.DocumentShareRepository;
import secure_vault.repository.FolderRepository;
import secure_vault.repository.RefreshTokenRepository;
import secure_vault.repository.UserRepository;
import secure_vault.repository.WebAuthnCredentialRepository;
import secure_vault.security.JwtService;
import secure_vault.security.RateLimitService;
import secure_vault.service.ActivityLogService;
import secure_vault.service.DocumentService;
import secure_vault.service.EmailService;
import secure_vault.service.UserService;
import secure_vault.storage.S3StorageService;
import secure_vault.storage.StorageService;
import secure_vault.util.TotpUtil;
import software.amazon.awssdk.awscore.exception.AwsErrorDetails;
import software.amazon.awssdk.core.checksums.RequestChecksumCalculation;
import software.amazon.awssdk.core.checksums.ResponseChecksumValidation;
import software.amazon.awssdk.core.client.config.SdkClientConfiguration;
import software.amazon.awssdk.core.client.config.SdkClientOption;
import software.amazon.awssdk.core.exception.SdkClientException;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.S3Exception;
import software.amazon.awssdk.services.s3.model.ServerSideEncryption;
import tools.jackson.databind.ObjectMapper;

import java.nio.charset.StandardCharsets;
import java.util.Optional;

import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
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
    void s3StorageServiceSupportsSupabaseCustomEndpointWithoutUnsupportedHeaders() {
        S3StorageService supabaseS3 = new S3StorageService(
                "ap-southeast-1",
                "locksyra-documents",
                "test-key",
                "test-secret",
                "https://demo.storage.supabase.co/storage/v1/s3",
                true
        );
        supabaseS3.init();
        S3Client builtClient = (S3Client) ReflectionTestUtils.getField(supabaseS3, "s3Client");
        assertThat(builtClient).isNotNull();
        assertThat(builtClient.serviceClientConfiguration().endpointOverride())
                .hasValue(java.net.URI.create("https://demo.storage.supabase.co/storage/v1/s3"));
        SdkClientConfiguration clientConfig = (SdkClientConfiguration) ReflectionTestUtils.getField(builtClient, "clientConfiguration");
        assertThat(clientConfig).isNotNull();
        assertThat(clientConfig.option(SdkClientOption.REQUEST_CHECKSUM_CALCULATION))
                .isEqualTo(RequestChecksumCalculation.WHEN_REQUIRED);
        assertThat(clientConfig.option(SdkClientOption.RESPONSE_CHECKSUM_VALIDATION))
                .isEqualTo(ResponseChecksumValidation.WHEN_REQUIRED);
        S3Configuration s3Config = (S3Configuration) clientConfig.option(SdkClientOption.SERVICE_CONFIGURATION);
        assertThat(s3Config).isNotNull();
        assertThat(s3Config.pathStyleAccessEnabled()).isTrue();
        assertThat(s3Config.chunkedEncodingEnabled()).isFalse();
        assertThat(supabaseS3.getProviderName()).isEqualTo("S3");

        S3Client mockS3 = mock(S3Client.class);
        ReflectionTestUtils.setField(supabaseS3, "s3Client", mockS3);

        byte[] pdfBytes = "%PDF-1.7".getBytes(StandardCharsets.US_ASCII);
        supabaseS3.store("users/1/doc.pdf", pdfBytes, "application/pdf");

        ArgumentCaptor<PutObjectRequest> captor = ArgumentCaptor.forClass(PutObjectRequest.class);
        verify(mockS3).putObject(captor.capture(), any(RequestBody.class));
        PutObjectRequest req = captor.getValue();
        assertThat(req.bucket()).isEqualTo("locksyra-documents");
        assertThat(req.key()).isEqualTo("users/1/doc.pdf");
        assertThat(req.contentType()).isEqualTo("application/pdf");
        assertThat(req.contentLength()).isEqualTo((long) pdfBytes.length);
        assertThat(req.serverSideEncryption()).isNull();
        assertThat(req.acl()).isNull();
    }

    @Test
    void s3StorageServiceLogsAwsErrorSafelyWithoutSecretsAndMapsStatusCodes() {
        Logger logger = (Logger) LoggerFactory.getLogger(S3StorageService.class);
        ListAppender<ILoggingEvent> appender = new ListAppender<>();
        appender.start();
        logger.addAppender(appender);
        try {
            S3StorageService supabaseS3 = new S3StorageService(
                    "ap-southeast-1",
                    "locksyra-documents",
                    "secret-access-key-id-value",
                    "secret-access-key-value",
                    "https://demo.storage.supabase.co/storage/v1/s3",
                    true
            );
            S3Client mockS3 = mock(S3Client.class);
            ReflectionTestUtils.setField(supabaseS3, "s3Client", mockS3);

            S3Exception badRequest = (S3Exception) S3Exception.builder()
                    .statusCode(400)
                    .requestId("req-400")
                    .awsErrorDetails(AwsErrorDetails.builder()
                            .errorCode("InvalidRequest")
                            .errorMessage("Unsupported header\nx-amz-sdk-checksum-algorithm")
                            .build())
                    .build();
            when(mockS3.putObject(any(PutObjectRequest.class), any(RequestBody.class))).thenThrow(badRequest);

            assertThatThrownBy(() -> supabaseS3.store("users/1/doc.pdf", "%PDF".getBytes(StandardCharsets.US_ASCII), "application/pdf"))
                    .isInstanceOf(StorageException.class)
                    .satisfies(ex -> {
                        StorageException se = (StorageException) ex;
                        assertThat(se.getStatus().value()).isEqualTo(500);
                        assertThat(se.getCode()).isEqualTo("STORAGE_UNAVAILABLE");
                    });

            S3Exception upstreamDown = (S3Exception) S3Exception.builder()
                    .statusCode(503)
                    .requestId("req-503")
                    .awsErrorDetails(AwsErrorDetails.builder()
                            .errorCode("SlowDown")
                            .errorMessage("Reduce your request rate")
                            .build())
                    .build();
            when(mockS3.getObject(any(GetObjectRequest.class))).thenThrow(upstreamDown);

            assertThatThrownBy(() -> supabaseS3.load("users/1/doc.pdf"))
                    .isInstanceOf(StorageException.class)
                    .satisfies(ex -> assertThat(((StorageException) ex).getStatus().value()).isEqualTo(503));

            S3Exception deleteDenied = (S3Exception) S3Exception.builder()
                    .statusCode(403)
                    .requestId("req-403")
                    .awsErrorDetails(AwsErrorDetails.builder()
                            .errorCode("AccessDenied")
                            .errorMessage("Access Denied")
                            .build())
                    .build();
            when(mockS3.deleteObject(any(DeleteObjectRequest.class))).thenThrow(deleteDenied);
            supabaseS3.delete("users/1/doc.pdf");

            String logs = appender.list.stream()
                    .map(ILoggingEvent::getFormattedMessage)
                    .reduce("", (a, b) -> a + "\n" + b);

            assertThat(logs)
                    .contains("S3 upload error for key users/1/doc.pdf (status=400, code=InvalidRequest, requestId=req-400): Unsupported header x-amz-sdk-checksum-algorithm")
                    .contains("S3 download error for key users/1/doc.pdf (status=503, code=SlowDown, requestId=req-503)")
                    .contains("S3 delete error for key users/1/doc.pdf (status=403, code=AccessDenied, requestId=req-403)")
                    .doesNotContain("secret-access-key-id-value")
                    .doesNotContain("secret-access-key-value");
        } finally {
            logger.detachAppender(appender);
        }
    }

    @Test
    void s3StorageServiceSetsAes256ForNativeAwsAndReturns503WhenUnavailable() {
        S3StorageService awsS3 = new S3StorageService("ap-southeast-1", "locksyra-documents", "", "", "", false);
        S3Client mockS3 = mock(S3Client.class);
        ReflectionTestUtils.setField(awsS3, "s3Client", mockS3);

        byte[] payload = "%PDF-1.7".getBytes(StandardCharsets.US_ASCII);
        awsS3.store("users/1/aws.pdf", payload, "application/pdf");

        ArgumentCaptor<PutObjectRequest> captor = ArgumentCaptor.forClass(PutObjectRequest.class);
        verify(mockS3).putObject(captor.capture(), any(RequestBody.class));
        assertThat(captor.getValue().serverSideEncryption()).isEqualTo(ServerSideEncryption.AES256);
        assertThat(captor.getValue().contentLength()).isEqualTo((long) payload.length);
        assertThat(captor.getValue().acl()).isNull();

        when(mockS3.getObject(any(GetObjectRequest.class))).thenThrow(SdkClientException.create("Connection refused"));
        assertThatThrownBy(() -> awsS3.load("users/1/aws.pdf"))
                .isInstanceOf(StorageException.class)
                .satisfies(ex -> assertThat(((StorageException) ex).getStatus().value()).isEqualTo(503));
    }

    @Test
    @SuppressWarnings("unchecked")
    void emailServiceSendsVerificationAndResetEmailsViaResend() {
        ObjectProvider<JavaMailSender> emptyMailSender = mock(ObjectProvider.class);
        EmailService emailService = new EmailService(
                "resend",
                "onboarding@resend.dev",
                "https://locksyra.vercel.app/",
                "re_test_dummy_key",
                emptyMailSender
        );
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        ReflectionTestUtils.setField(emailService, "restClient", builder.build());

        server.expect(requestTo("https://api.resend.com/emails"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer re_test_dummy_key"))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.from").value("onboarding@resend.dev"))
                .andExpect(jsonPath("$.to[0]").value("owner@example.com"))
                .andExpect(jsonPath("$.subject").value("Verify your Locksyra email"))
                .andExpect(jsonPath("$.html").value(org.hamcrest.Matchers.containsString(
                        "https://locksyra.vercel.app/verify-email?token=verify-token-123")))
                .andRespond(withSuccess("{\"id\":\"msg_1\"}", MediaType.APPLICATION_JSON));

        server.expect(requestTo("https://api.resend.com/emails"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer re_test_dummy_key"))
                .andExpect(jsonPath("$.from").value("onboarding@resend.dev"))
                .andExpect(jsonPath("$.to[0]").value("owner@example.com"))
                .andExpect(jsonPath("$.subject").value("Reset your Locksyra password"))
                .andExpect(jsonPath("$.html").value(org.hamcrest.Matchers.containsString(
                        "https://locksyra.vercel.app/reset-password?token=reset-token-456")))
                .andRespond(withSuccess("{\"id\":\"msg_2\"}", MediaType.APPLICATION_JSON));

        emailService.sendVerificationEmail("owner@example.com", "Owner User", "verify-token-123");
        emailService.sendPasswordResetEmail("owner@example.com", "Owner User", "reset-token-456");
        server.verify();
    }

    @Test
    @SuppressWarnings("unchecked")
    void emailServiceHandlesResendFailuresAndMissingKeyWithoutLeakingSecretsOrTokens() {
        Logger logger = (Logger) LoggerFactory.getLogger(EmailService.class);
        ListAppender<ILoggingEvent> appender = new ListAppender<>();
        appender.start();
        logger.addAppender(appender);
        try {
            ObjectProvider<JavaMailSender> emptyMailSender = mock(ObjectProvider.class);
            EmailService emailService = new EmailService(
                    "resend",
                    "onboarding@resend.dev",
                    "https://locksyra.vercel.app",
                    "re_test_secret_key",
                    emptyMailSender
            );
            RestClient.Builder builder = RestClient.builder();
            MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
            ReflectionTestUtils.setField(emailService, "restClient", builder.build());

            server.expect(requestTo("https://api.resend.com/emails"))
                    .andRespond(withStatus(HttpStatus.FORBIDDEN));
            server.expect(requestTo("https://api.resend.com/emails"))
                    .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));

            emailService.sendVerificationEmail("external@example.com", "External User", "secret-verify-token");
            emailService.sendPasswordResetEmail("external@example.com", "External User", "secret-reset-token");
            server.verify();

            EmailService missingKeyService = new EmailService(
                    "resend",
                    "onboarding@resend.dev",
                    "https://locksyra.vercel.app",
                    "",
                    emptyMailSender
            );
            missingKeyService.sendVerificationEmail("external@example.com", "External User", "secret-missing-key-token");

            String allLogs = appender.list.stream()
                    .map(ILoggingEvent::getFormattedMessage)
                    .reduce("", (a, b) -> a + "\n" + b);

            assertThat(allLogs)
                    .contains("HTTP 403")
                    .contains("HTTP 503")
                    .contains("RESEND_API_KEY is missing")
                    .doesNotContain("re_test_secret_key")
                    .doesNotContain("secret-verify-token")
                    .doesNotContain("secret-reset-token")
                    .doesNotContain("secret-missing-key-token")
                    .doesNotContain("[DEV MAIL]");
        } finally {
            logger.detachAppender(appender);
        }
    }

    @Test
    void userServiceAcquiresPessimisticWriteLockForAllTwoFactorTransitionsAndDoesNotFallback() {
        UserRepository lockedUserRepo = mock(UserRepository.class);
        RefreshTokenRepository refreshRepo = mock(RefreshTokenRepository.class);
        WebAuthnCredentialRepository passkeyRepo = mock(WebAuthnCredentialRepository.class);
        PasswordEncoder encoder = mock(PasswordEncoder.class);
        ActivityLogService logService = mock(ActivityLogService.class);

        UserService userService = new UserService(
                lockedUserRepo,
                refreshRepo,
                passkeyRepo,
                encoder,
                logService
        );

        User user = User.builder()
                .id(1L)
                .email("lock@locksyra.app")
                .fullName("Lock User")
                .passwordHash("encoded-pw")
                .role(Role.USER)
                .emailVerified(true)
                .build();

        when(lockedUserRepo.findByIdForUpdate(1L)).thenReturn(Optional.of(user));
        when(lockedUserRepo.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));
        when(encoder.matches("VaultPass123", "encoded-pw")).thenReturn(true);

        var setupResp = userService.setupTwoFactor(1L, null);
        String validCode = String.format("%06d", TotpUtil.generateCurrentCode(setupResp.secret()));
        MockHttpServletRequest httpReq = new MockHttpServletRequest();

        userService.enableTwoFactor(1L, new AuthDtos.TwoFactorCodeRequest(validCode), httpReq);
        userService.cancelTwoFactorSetup(1L);
        String disableCode = String.format("%06d", TotpUtil.generateCurrentCode(user.getTwoFactorSecret()));
        userService.disableTwoFactor(1L, new AuthDtos.TwoFactorDisableRequest("VaultPass123", disableCode), httpReq);

        verify(lockedUserRepo, times(4)).findByIdForUpdate(1L);
        verify(lockedUserRepo, never()).findById(any());

        when(lockedUserRepo.findByIdForUpdate(2L)).thenThrow(new CannotAcquireLockException("Lock timeout"));
        assertThatThrownBy(() -> userService.setupTwoFactor(2L, null))
                .isInstanceOf(ConflictException.class);
        assertThatThrownBy(() -> userService.enableTwoFactor(2L, new AuthDtos.TwoFactorCodeRequest("123456"), httpReq))
                .isInstanceOf(ConflictException.class);
        assertThatThrownBy(() -> userService.cancelTwoFactorSetup(2L))
                .isInstanceOf(ConflictException.class);
        assertThatThrownBy(() -> userService.disableTwoFactor(2L, new AuthDtos.TwoFactorDisableRequest("VaultPass123", "123456"), httpReq))
                .isInstanceOf(ConflictException.class);
        verify(lockedUserRepo, never()).findById(2L);
    }
}
