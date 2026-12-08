package secure_vault.service;

import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClient;
import secure_vault.dto.AuthDtos;
import secure_vault.dto.WebAuthnDtos;
import secure_vault.entity.*;
import secure_vault.exception.BadRequestException;
import secure_vault.exception.ConflictException;
import secure_vault.exception.UnauthorizedException;
import secure_vault.repository.EmailVerificationRepository;
import secure_vault.repository.PasswordResetTokenRepository;
import secure_vault.repository.RefreshTokenRepository;
import secure_vault.repository.UserRepository;
import secure_vault.security.JwtService;
import secure_vault.security.RateLimitService;
import secure_vault.util.ClientMetadataUtil;
import secure_vault.util.HashUtil;
import secure_vault.util.TotpUtil;

import java.time.Instant;
import java.util.Locale;
import java.util.Map;

@Service
@RequiredArgsConstructor
@Slf4j
public class AuthService {

    private final UserRepository userRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final EmailVerificationRepository emailVerificationRepository;
    private final PasswordResetTokenRepository passwordResetTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final EmailService emailService;
    private final ActivityLogService activityLogService;
    private final RateLimitService rateLimitService;
    private final WebAuthnService webAuthnService;

    @Value("${app.jwt.refresh-expiration-ms:604800000}")
    private long refreshExpirationMs;

    @Value("${app.auth.require-email-verification:false}")
    private boolean requireEmailVerification;

    @Value("${app.storage.default-quota-bytes:1073741824}")
    private long defaultQuotaBytes;

    @Value("${app.auth.google-client-id:}")
    private String googleClientId;

    private final RestClient restClient = RestClient.create();

    @Transactional
    public AuthDtos.AuthResponse register(AuthDtos.RegisterRequest req, HttpServletRequest httpReq) {
        String ip = ClientMetadataUtil.extractIp(httpReq);
        rateLimitService.checkLimit("register:" + ip, 10, 60);

        String normalizedEmail = req.email().trim().toLowerCase(Locale.ROOT);
        if (userRepository.existsByEmailIgnoreCase(normalizedEmail)) {
            throw new ConflictException("An account with this email already exists.");
        }

        User user = User.builder()
                .email(normalizedEmail)
                .fullName(req.fullName().trim())
                .passwordHash(passwordEncoder.encode(req.password()))
                .role(Role.USER)
                .emailVerified(false)
                .storageQuotaBytes(defaultQuotaBytes)
                .storageUsedBytes(0L)
                .build();

        user = userRepository.save(user);
        createAndSendEmailVerification(user);
        activityLogService.log(user, ActivityAction.USER_REGISTERED, null, null, null,
                "Account created", httpReq);

        return issueTokensForUser(user, httpReq);
    }

    @Transactional
    public AuthDtos.AuthResponse login(AuthDtos.LoginRequest req, HttpServletRequest httpReq) {
        String ip = ClientMetadataUtil.extractIp(httpReq);
        String email = req.email().trim().toLowerCase(Locale.ROOT);
        rateLimitService.checkLimit("login:" + ip + ":" + email, 10, 60);

        User user = userRepository.findByEmailIgnoreCase(email)
                .orElseThrow(() -> new UnauthorizedException("Invalid email or password."));

        if (user.getPasswordHash() == null || !passwordEncoder.matches(req.password(), user.getPasswordHash())) {
            throw new UnauthorizedException("Invalid email or password.");
        }

        if (requireEmailVerification && !user.isEmailVerified()) {
            throw new UnauthorizedException("Please verify your email address before signing in.");
        }

        if (user.isTwoFactorEnabled()) {
            String mfaToken = jwtService.generateMfaPendingToken(user);
            return new AuthDtos.AuthResponse(true, mfaToken, null, null, 0, null);
        }

        activityLogService.log(user, ActivityAction.USER_LOGIN, null, null, null,
                "Signed in with password", httpReq);
        return issueTokensForUser(user, httpReq);
    }

    @Transactional
    public AuthDtos.AuthResponse verifyTwoFactorLogin(AuthDtos.TwoFactorLoginVerifyRequest req, HttpServletRequest httpReq) {
        String ip = ClientMetadataUtil.extractIp(httpReq);
        rateLimitService.checkLimit("mfa:" + ip, 10, 60);

        Long userId = jwtService.extractUserIdFromMfaToken(req.mfaToken());
        if (userId == null) {
            throw new UnauthorizedException("Invalid or expired two-factor authentication session.");
        }

        User user = userRepository.findById(userId)
                .orElseThrow(() -> new UnauthorizedException("User not found."));

        if (!user.isTwoFactorEnabled() || user.getTwoFactorSecret() == null) {
            throw new BadRequestException("Two-factor authentication is not enabled for this account.");
        }

        if (!TotpUtil.verifyCode(user.getTwoFactorSecret(), req.code())) {
            throw new UnauthorizedException("Invalid 6-digit verification code.");
        }

        activityLogService.log(user, ActivityAction.USER_LOGIN, null, null, null,
                "Signed in with password + 2FA", httpReq);
        return issueTokensForUser(user, httpReq);
    }

    @Transactional
    public AuthDtos.AuthResponse refresh(AuthDtos.RefreshRequest req, HttpServletRequest httpReq) {
        String tokenHash = HashUtil.sha256Hex(req.refreshToken());
        RefreshToken existing = refreshTokenRepository.findByTokenHash(tokenHash)
                .orElseThrow(() -> new UnauthorizedException("Invalid refresh token."));

        if (!existing.isValid()) {
            throw new UnauthorizedException("Refresh token has expired or been revoked.");
        }

        // Rotate refresh token
        existing.setRevoked(true);
        refreshTokenRepository.save(existing);

        return issueTokensForUser(existing.getUser(), httpReq);
    }

    @Transactional
    public void logout(AuthDtos.RefreshRequest req, HttpServletRequest httpReq) {
        if (req == null || req.refreshToken() == null || req.refreshToken().isBlank()) {
            return;
        }
        String tokenHash = HashUtil.sha256Hex(req.refreshToken());
        refreshTokenRepository.findByTokenHash(tokenHash).ifPresent(token -> {
            token.setRevoked(true);
            refreshTokenRepository.save(token);
            activityLogService.log(token.getUser(), ActivityAction.USER_LOGOUT, null, null, null,
                    "Signed out", httpReq);
        });
    }

    @Transactional
    public void verifyEmail(String rawToken, HttpServletRequest httpReq) {
        String hash = HashUtil.sha256Hex(rawToken);
        EmailVerification verification = emailVerificationRepository.findByTokenHash(hash)
                .orElseThrow(() -> new BadRequestException("Invalid verification token."));

        User user = verification.getUser();
        if (verification.isUsed()) {
            if (user.isEmailVerified() && Instant.now().isBefore(verification.getExpiresAt())) {
                return; // Idempotent for duplicate clicks / StrictMode / scanner prefetch
            }
            throw new BadRequestException("Verification link has already been used.");
        }

        if (!verification.isValid()) {
            throw new BadRequestException("Verification link has expired.");
        }

        verification.setUsed(true);
        emailVerificationRepository.save(verification);

        user.setEmailVerified(true);
        userRepository.save(user);

        activityLogService.log(user, ActivityAction.EMAIL_VERIFIED, null, null, null,
                "Email address verified", httpReq);
    }

    @Transactional
    public void resendVerification(Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new UnauthorizedException("User not found."));
        if (user.isEmailVerified()) {
            throw new BadRequestException("Your email is already verified.");
        }
        createAndSendEmailVerification(user);
    }

    @Transactional
    public void forgotPassword(AuthDtos.ForgotPasswordRequest req, HttpServletRequest httpReq) {
        String ip = ClientMetadataUtil.extractIp(httpReq);
        rateLimitService.checkLimit("forgot:" + ip, 5, 60);

        String email = req.email().trim().toLowerCase(Locale.ROOT);
        userRepository.findByEmailIgnoreCase(email).ifPresent(user -> {
            String rawToken = HashUtil.generateSecureToken(32);
            PasswordResetToken reset = PasswordResetToken.builder()
                    .user(user)
                    .tokenHash(HashUtil.sha256Hex(rawToken))
                    .expiresAt(Instant.now().plusSeconds(3600))
                    .used(false)
                    .build();
            passwordResetTokenRepository.save(reset);
            emailService.sendPasswordResetEmail(user.getEmail(), user.getFullName(), rawToken);
        });
    }

    @Transactional
    public void resetPassword(AuthDtos.ResetPasswordRequest req, HttpServletRequest httpReq) {
        String hash = HashUtil.sha256Hex(req.token());
        PasswordResetToken reset = passwordResetTokenRepository.findByTokenHash(hash)
                .orElseThrow(() -> new BadRequestException("Invalid password reset token."));

        if (!reset.isValid()) {
            throw new BadRequestException("Password reset link has expired or already been used.");
        }

        reset.setUsed(true);
        passwordResetTokenRepository.save(reset);

        User user = reset.getUser();
        user.setPasswordHash(passwordEncoder.encode(req.newPassword()));
        userRepository.save(user);

        refreshTokenRepository.revokeAllByUserId(user.getId());
        activityLogService.log(user, ActivityAction.PASSWORD_RESET, null, null, null,
                "Password reset completed", httpReq);
    }

    @Transactional
    public AuthDtos.AuthResponse authenticateWithGoogle(AuthDtos.GoogleAuthRequest req, HttpServletRequest httpReq) {
        if (googleClientId == null || googleClientId.isBlank()) {
            throw new BadRequestException("Google OAuth is not configured on this server (missing GOOGLE_CLIENT_ID).");
        }

        Map<String, Object> tokenInfo;
        try {
            tokenInfo = restClient.get()
                    .uri("https://oauth2.googleapis.com/tokeninfo?id_token={token}", req.idToken())
                    .retrieve()
                    .body(new ParameterizedTypeReference<>() {});
        } catch (Exception e) {
            throw new UnauthorizedException("Invalid Google ID token.");
        }

        if (tokenInfo == null || !googleClientId.equals(tokenInfo.get("aud"))) {
            throw new UnauthorizedException("Google ID token audience mismatch.");
        }
        String email = tokenInfo.get("email") != null ? tokenInfo.get("email").toString().toLowerCase(Locale.ROOT) : null;
        String sub = tokenInfo.get("sub") != null ? tokenInfo.get("sub").toString() : null;
        boolean verified = "true".equalsIgnoreCase(String.valueOf(tokenInfo.get("email_verified")));

        if (email == null || sub == null || !verified) {
            throw new UnauthorizedException("Google account email is missing or unverified.");
        }

        String name = tokenInfo.get("name") != null ? tokenInfo.get("name").toString() : email.split("@")[0];
        String picture = tokenInfo.get("picture") != null ? tokenInfo.get("picture").toString() : null;

        User user = userRepository.findByOauthProviderAndOauthProviderId("google", sub)
                .or(() -> userRepository.findByEmailIgnoreCase(email))
                .orElseGet(() -> userRepository.save(User.builder()
                        .email(email)
                        .fullName(name)
                        .avatarUrl(picture)
                        .oauthProvider("google")
                        .oauthProviderId(sub)
                        .emailVerified(true)
                        .role(Role.USER)
                        .storageQuotaBytes(defaultQuotaBytes)
                        .storageUsedBytes(0L)
                        .build()));

        if (user.getOauthProvider() == null) {
            user.setOauthProvider("google");
            user.setOauthProviderId(sub);
            user.setEmailVerified(true);
            if (user.getAvatarUrl() == null && picture != null) {
                user.setAvatarUrl(picture);
            }
            user = userRepository.save(user);
        }

        if (user.isTwoFactorEnabled()) {
            String mfaToken = jwtService.generateMfaPendingToken(user);
            return new AuthDtos.AuthResponse(true, mfaToken, null, null, 0, null);
        }

        activityLogService.log(user, ActivityAction.USER_LOGIN, null, null, null,
                "Signed in with Google", httpReq);
        return issueTokensForUser(user, httpReq);
    }

    @Transactional
    public AuthDtos.AuthResponse finishWebAuthnLogin(WebAuthnDtos.LoginFinishRequest req, HttpServletRequest httpReq) {
        User user = webAuthnService.finishLogin(req);
        activityLogService.log(user, ActivityAction.USER_LOGIN, null, null, null,
                "Signed in with Passkey", httpReq);
        return issueTokensForUser(user, httpReq);
    }

    public AuthDtos.AuthResponse issueTokensForUser(User user, HttpServletRequest httpReq) {
        String accessToken = jwtService.generateAccessToken(user);
        String rawRefreshToken = HashUtil.generateSecureToken(48);

        RefreshToken refreshToken = RefreshToken.builder()
                .user(user)
                .tokenHash(HashUtil.sha256Hex(rawRefreshToken))
                .expiresAt(Instant.now().plusMillis(refreshExpirationMs))
                .revoked(false)
                .userAgent(ClientMetadataUtil.extractUserAgent(httpReq))
                .ipAddress(ClientMetadataUtil.extractIp(httpReq))
                .build();
        refreshTokenRepository.save(refreshToken);

        return new AuthDtos.AuthResponse(
                false,
                null,
                accessToken,
                rawRefreshToken,
                jwtService.getAccessExpirationSeconds(),
                toUserProfile(user)
        );
    }

    private void createAndSendEmailVerification(User user) {
        String rawToken = HashUtil.generateSecureToken(32);
        EmailVerification verification = EmailVerification.builder()
                .user(user)
                .tokenHash(HashUtil.sha256Hex(rawToken))
                .expiresAt(Instant.now().plusSeconds(86400))
                .used(false)
                .build();
        emailVerificationRepository.save(verification);
        emailService.sendVerificationEmail(user.getEmail(), user.getFullName(), rawToken);
    }

    public static AuthDtos.UserProfileResponse toUserProfile(User user) {
        return new AuthDtos.UserProfileResponse(
                user.getId(),
                user.getEmail(),
                user.getFullName(),
                user.getAvatarUrl(),
                user.getRole().name(),
                user.isEmailVerified(),
                user.isTwoFactorEnabled(),
                user.getPasswordHash() != null && !user.getPasswordHash().isBlank(),
                user.getOauthProvider(),
                user.getStorageQuotaBytes(),
                user.getStorageUsedBytes(),
                user.getCreatedAt()
        );
    }
}
