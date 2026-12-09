package secure_vault.service;

import jakarta.persistence.LockTimeoutException;
import jakarta.persistence.PessimisticLockException;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import secure_vault.dto.AuthDtos;
import secure_vault.dto.UserDtos;
import secure_vault.entity.ActivityAction;
import secure_vault.entity.User;
import secure_vault.entity.WebAuthnCredential;
import secure_vault.exception.BadRequestException;
import secure_vault.exception.ConflictException;
import secure_vault.exception.ResourceNotFoundException;
import secure_vault.repository.RefreshTokenRepository;
import secure_vault.repository.UserRepository;
import secure_vault.repository.WebAuthnCredentialRepository;
import secure_vault.util.TotpUtil;

import java.time.Instant;
import java.util.List;

@Service
@RequiredArgsConstructor
public class UserService {

    private static final long PENDING_TOTP_TTL_SECONDS = 600;

    private final UserRepository userRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final WebAuthnCredentialRepository webAuthnCredentialRepository;
    private final PasswordEncoder passwordEncoder;
    private final ActivityLogService activityLogService;

    @Transactional(readOnly = true)
    public AuthDtos.UserProfileResponse getProfile(Long userId) {
        User user = getUserOrThrow(userId);
        return AuthService.toUserProfile(user);
    }

    @Transactional
    public AuthDtos.UserProfileResponse updateProfile(Long userId, UserDtos.UpdateProfileRequest req, HttpServletRequest httpReq) {
        User user = getUserOrThrow(userId);
        user.setFullName(req.fullName().trim());
        user.setAvatarUrl(req.avatarUrl() != null && !req.avatarUrl().isBlank() ? req.avatarUrl().trim() : null);
        user = userRepository.save(user);

        activityLogService.log(user, ActivityAction.PROFILE_UPDATED, null, null, null,
                "Updated profile settings", httpReq);
        return AuthService.toUserProfile(user);
    }

    @Transactional
    public void changePassword(Long userId, UserDtos.ChangePasswordRequest req, HttpServletRequest httpReq) {
        User user = getUserOrThrow(userId);
        if (user.getPasswordHash() != null && !user.getPasswordHash().isBlank()) {
            if (req.currentPassword() == null || !passwordEncoder.matches(req.currentPassword(), user.getPasswordHash())) {
                throw new BadRequestException("Current password is incorrect.");
            }
        }
        user.setPasswordHash(passwordEncoder.encode(req.newPassword()));
        userRepository.save(user);

        activityLogService.log(user, ActivityAction.PASSWORD_CHANGED, null, null, null,
                "Changed account password", httpReq);
    }

    @Transactional
    public AuthDtos.TwoFactorSetupResponse setupTwoFactor(Long userId, AuthDtos.TwoFactorSetupRequest req) {
        User user = getUserForUpdateOrThrow(userId);
        if (user.isTwoFactorEnabled()) {
            verifyActiveTwoFactorReauth(
                    user,
                    req != null ? req.currentPassword() : null,
                    req != null ? req.currentCode() : null
            );
        }

        String pendingSecret = TotpUtil.generateSecret();
        user.setTwoFactorPendingSecret(pendingSecret);
        user.setTwoFactorPendingExpiresAt(Instant.now().plusSeconds(PENDING_TOTP_TTL_SECONDS));
        userRepository.save(user);
        String uri = TotpUtil.buildOtpAuthUri("Locksyra", user.getEmail(), pendingSecret);
        return new AuthDtos.TwoFactorSetupResponse(pendingSecret, uri);
    }

    @Transactional(noRollbackFor = BadRequestException.class)
    public AuthDtos.UserProfileResponse enableTwoFactor(Long userId, AuthDtos.TwoFactorCodeRequest req, HttpServletRequest httpReq) {
        User user = getUserForUpdateOrThrow(userId);
        String pendingSecret = user.getTwoFactorPendingSecret();
        Instant pendingExpiresAt = user.getTwoFactorPendingExpiresAt();
        if (pendingSecret == null || pendingSecret.isBlank()) {
            if (pendingExpiresAt != null) {
                user.setTwoFactorPendingExpiresAt(null);
                userRepository.save(user);
            }
            throw new BadRequestException("Please initialize two-factor setup first.");
        }
        if (pendingExpiresAt == null || Instant.now().isAfter(pendingExpiresAt)) {
            user.setTwoFactorPendingSecret(null);
            user.setTwoFactorPendingExpiresAt(null);
            userRepository.save(user);
            throw new BadRequestException("Two-factor setup has expired. Please start setup again.");
        }
        if (!TotpUtil.verifyCode(pendingSecret, req.code())) {
            throw new BadRequestException("Invalid 6-digit verification code.");
        }
        user.setTwoFactorSecret(pendingSecret);
        user.setTwoFactorPendingSecret(null);
        user.setTwoFactorPendingExpiresAt(null);
        user.setTwoFactorEnabled(true);
        user = userRepository.save(user);

        activityLogService.log(user, ActivityAction.TWO_FACTOR_ENABLED, null, null, null,
                "Enabled two-factor authentication", httpReq);
        return AuthService.toUserProfile(user);
    }

    @Transactional
    public void cancelTwoFactorSetup(Long userId) {
        User user = getUserForUpdateOrThrow(userId);
        user.setTwoFactorPendingSecret(null);
        user.setTwoFactorPendingExpiresAt(null);
        userRepository.save(user);
    }

    @Transactional
    public AuthDtos.UserProfileResponse disableTwoFactor(Long userId, AuthDtos.TwoFactorDisableRequest req, HttpServletRequest httpReq) {
        User user = getUserForUpdateOrThrow(userId);
        if (!user.isTwoFactorEnabled() || user.getTwoFactorSecret() == null) {
            throw new BadRequestException("Two-factor authentication is not currently enabled.");
        }
        verifyActiveTwoFactorReauth(user, req.currentPassword(), req.code());

        user.setTwoFactorEnabled(false);
        user.setTwoFactorSecret(null);
        user.setTwoFactorPendingSecret(null);
        user.setTwoFactorPendingExpiresAt(null);
        user = userRepository.save(user);

        activityLogService.log(user, ActivityAction.TWO_FACTOR_DISABLED, null, null, null,
                "Disabled two-factor authentication", httpReq);
        return AuthService.toUserProfile(user);
    }

    private void verifyActiveTwoFactorReauth(User user, String currentPassword, String currentCode) {
        if (user.getPasswordHash() != null && !user.getPasswordHash().isBlank()) {
            if (currentPassword == null || currentPassword.isBlank()
                    || !passwordEncoder.matches(currentPassword, user.getPasswordHash())) {
                throw new BadRequestException("Current password is incorrect.");
            }
        }
        if (user.getTwoFactorSecret() == null || currentCode == null
                || !TotpUtil.verifyCode(user.getTwoFactorSecret(), currentCode)) {
            throw new BadRequestException("Invalid 6-digit verification code.");
        }
    }

    @Transactional(readOnly = true)
    public List<UserDtos.PasskeySummaryResponse> listPasskeys(Long userId) {
        return webAuthnCredentialRepository.findByUserIdOrderByCreatedAtDesc(userId)
                .stream()
                .map(c -> new UserDtos.PasskeySummaryResponse(
                        c.getId(),
                        c.getLabel(),
                        c.getTransports(),
                        c.getCreatedAt(),
                        c.getLastUsedAt()
                ))
                .toList();
    }

    @Transactional
    public void deletePasskey(Long userId, Long credentialRowId, HttpServletRequest httpReq) {
        WebAuthnCredential credential = webAuthnCredentialRepository.findByIdAndUserId(credentialRowId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Passkey not found."));
        String label = credential.getLabel();
        webAuthnCredentialRepository.delete(credential);
        activityLogService.log(getUserOrThrow(userId), ActivityAction.PASSKEY_REMOVED, null, null, null,
                "Removed passkey '" + label + "'", httpReq);
    }

    @Transactional(readOnly = true)
    public List<UserDtos.SessionSummaryResponse> listActiveSessions(Long userId) {
        return refreshTokenRepository
                .findByUserIdAndRevokedFalseAndExpiresAtAfterOrderByCreatedAtDesc(userId, java.time.Instant.now())
                .stream()
                .map(rt -> new UserDtos.SessionSummaryResponse(
                        rt.getId(),
                        rt.getUserAgent(),
                        rt.getIpAddress(),
                        rt.getExpiresAt(),
                        rt.getCreatedAt()
                ))
                .toList();
    }

    @Transactional
    public void revokeSession(Long userId, Long sessionId, HttpServletRequest httpReq) {
        var token = refreshTokenRepository.findByIdAndUserId(sessionId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Session not found."));
        token.setRevoked(true);
        refreshTokenRepository.save(token);
        activityLogService.log(getUserOrThrow(userId), ActivityAction.USER_LOGOUT, null, null, null,
                "Revoked session from " + token.getIpAddress(), httpReq);
    }

    @Transactional
    public void revokeAllSessions(Long userId, HttpServletRequest httpReq) {
        refreshTokenRepository.revokeAllByUserId(userId);
        activityLogService.log(getUserOrThrow(userId), ActivityAction.USER_LOGOUT, null, null, null,
                "Revoked all active sessions", httpReq);
    }

    public User getUserOrThrow(Long userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found."));
    }

    private User getUserForUpdateOrThrow(Long userId) {
        try {
            return userRepository.findByIdForUpdate(userId)
                    .orElseThrow(() -> new ResourceNotFoundException("User not found."));
        } catch (PessimisticLockingFailureException | LockTimeoutException | PessimisticLockException ex) {
            throw new ConflictException("Another security update is already in progress. Please try again.");
        }
    }
}
