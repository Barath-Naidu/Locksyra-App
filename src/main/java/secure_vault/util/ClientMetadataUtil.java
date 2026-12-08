package secure_vault.util;

import jakarta.servlet.http.HttpServletRequest;

public final class ClientMetadataUtil {

    private ClientMetadataUtil() {
    }

    public static String extractIp(HttpServletRequest request) {
        if (request == null) {
            return "unknown";
        }
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            String first = forwarded.split(",")[0].trim();
            if (!first.isEmpty()) {
                return truncate(first, 64);
            }
        }
        String realIp = request.getHeader("X-Real-IP");
        if (realIp != null && !realIp.isBlank()) {
            return truncate(realIp.trim(), 64);
        }
        return truncate(request.getRemoteAddr(), 64);
    }

    public static String extractUserAgent(HttpServletRequest request) {
        if (request == null) {
            return "unknown";
        }
        String ua = request.getHeader("User-Agent");
        return ua == null || ua.isBlank() ? "unknown" : truncate(ua, 255);
    }

    private static String truncate(String value, int maxLen) {
        if (value == null) {
            return "unknown";
        }
        return value.length() <= maxLen ? value : value.substring(0, maxLen);
    }
}
