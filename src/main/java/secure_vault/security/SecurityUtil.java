package secure_vault.security;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import secure_vault.exception.UnauthorizedException;

public final class SecurityUtil {

    private SecurityUtil() {
    }

    public static VaultUserDetails getCurrentUserDetails() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !(auth.getPrincipal() instanceof VaultUserDetails details)) {
            throw new UnauthorizedException("Authentication required.");
        }
        return details;
    }

    public static Long getCurrentUserId() {
        return getCurrentUserDetails().getId();
    }
}
