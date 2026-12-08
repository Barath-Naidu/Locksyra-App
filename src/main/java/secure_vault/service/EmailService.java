package secure_vault.service;

import jakarta.mail.internet.MimeMessage;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.util.List;
import java.util.Map;

@Service
@Slf4j
public class EmailService {

    private final String provider;
    private final String fromAddress;
    private final String frontendUrl;
    private final String resendApiKey;
    private final ObjectProvider<JavaMailSender> mailSenderProvider;
    private final RestClient restClient;

    public EmailService(
            @Value("${app.mail.provider:log}") String provider,
            @Value("${app.mail.from:no-reply@locksyra.app}") String fromAddress,
            @Value("${app.frontend-url:http://localhost:5173}") String frontendUrl,
            @Value("${app.mail.resend-api-key:}") String resendApiKey,
            ObjectProvider<JavaMailSender> mailSenderProvider) {
        this.provider = provider;
        this.fromAddress = fromAddress;
        this.frontendUrl = frontendUrl;
        this.resendApiKey = resendApiKey;
        this.mailSenderProvider = mailSenderProvider;
        this.restClient = RestClient.create();
    }

    public void sendVerificationEmail(String toEmail, String fullName, String rawToken) {
        String verifyUrl = frontendUrl + "/verify-email?token=" + rawToken;
        String subject = "Verify your Locksyra email";
        String html = "<div style='font-family:Inter,Arial,sans-serif;max-width:560px;margin:auto;padding:24px'>"
                + "<h2 style='color:#0f172a'>Verify your email address</h2>"
                + "<p>Hi " + escapeHtml(fullName) + ",</p>"
                + "<p>Welcome to <strong>Locksyra</strong> — Your Documents. Your Control. Your Security. Confirm your email address to complete your account verification:</p>"
                + "<p style='margin:24px 0'><a href='" + verifyUrl + "' style='background:#0f172a;color:#fff;padding:12px 20px;border-radius:8px;text-decoration:none;display:inline-block'>Verify Email</a></p>"
                + "<p style='color:#64748b;font-size:13px'>This link expires in 24 hours. If you did not create this account, you can ignore this email.</p>"
                + "</div>";
        dispatch(toEmail, subject, html, verifyUrl);
    }

    public void sendPasswordResetEmail(String toEmail, String fullName, String rawToken) {
        String resetUrl = frontendUrl + "/reset-password?token=" + rawToken;
        String subject = "Reset your Locksyra password";
        String html = "<div style='font-family:Inter,Arial,sans-serif;max-width:560px;margin:auto;padding:24px'>"
                + "<h2 style='color:#0f172a'>Password reset request</h2>"
                + "<p>Hi " + escapeHtml(fullName) + ",</p>"
                + "<p>We received a request to reset your password. Click below to choose a new password:</p>"
                + "<p style='margin:24px 0'><a href='" + resetUrl + "' style='background:#0f172a;color:#fff;padding:12px 20px;border-radius:8px;text-decoration:none;display:inline-block'>Reset Password</a></p>"
                + "<p style='color:#64748b;font-size:13px'>This link expires in 1 hour. If you didn't request this, no action is needed.</p>"
                + "</div>";
        dispatch(toEmail, subject, html, resetUrl);
    }

    private void dispatch(String toEmail, String subject, String html, String actionUrlForDevLog) {
        if ("resend".equalsIgnoreCase(provider) && resendApiKey != null && !resendApiKey.isBlank()) {
            try {
                restClient.post()
                        .uri("https://api.resend.com/emails")
                        .header("Authorization", "Bearer " + resendApiKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body(Map.of(
                                "from", fromAddress,
                                "to", List.of(toEmail),
                                "subject", subject,
                                "html", html
                        ))
                        .retrieve()
                        .toBodilessEntity();
                log.info("Dispatched '{}' email via Resend to {}", subject, maskEmail(toEmail));
                return;
            } catch (Exception e) {
                log.error("Resend email delivery failed for {}: {}", maskEmail(toEmail), e.getMessage());
            }
        }

        if ("smtp".equalsIgnoreCase(provider)) {
            JavaMailSender sender = mailSenderProvider.getIfAvailable();
            if (sender != null) {
                try {
                    MimeMessage message = sender.createMimeMessage();
                    MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");
                    helper.setFrom(fromAddress);
                    helper.setTo(toEmail);
                    helper.setSubject(subject);
                    helper.setText(html, true);
                    sender.send(message);
                    log.info("Dispatched '{}' email via SMTP to {}", subject, maskEmail(toEmail));
                    return;
                } catch (Exception e) {
                    log.error("SMTP email delivery failed for {}: {}", maskEmail(toEmail), e.getMessage());
                }
            }
        }

        log.info("[DEV MAIL] To: {} | Subject: {} | Action URL: {}", maskEmail(toEmail), subject, actionUrlForDevLog);
    }

    private static String maskEmail(String email) {
        int at = email.indexOf('@');
        if (at <= 1) {
            return "***";
        }
        return email.charAt(0) + "***" + email.substring(at);
    }

    private static String escapeHtml(String input) {
        if (input == null) {
            return "";
        }
        return input.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;");
    }
}
