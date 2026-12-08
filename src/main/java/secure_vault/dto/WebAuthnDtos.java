package secure_vault.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.List;

public final class WebAuthnDtos {

    private WebAuthnDtos() {}

    public record RegisterOptionsRequest(
            @Size(max = 100)
            String label
    ) {}

    public record RegisterOptionsResponse(
            String challenge,
            String rpId,
            String rpName,
            String userId,
            String userEmail,
            String userDisplayName,
            List<String> excludeCredentialIds
    ) {}

    public record RegisterFinishRequest(
            @NotBlank String challenge,
            @NotBlank String credentialId,
            @NotBlank String clientDataJSON,
            @NotBlank String attestationObject,
            String label,
            List<String> transports
    ) {}

    public record LoginOptionsRequest(
            String email
    ) {}

    public record LoginOptionsResponse(
            String challenge,
            String rpId,
            List<String> allowCredentialIds
    ) {}

    public record LoginFinishRequest(
            @NotBlank String challenge,
            @NotBlank String credentialId,
            @NotBlank String clientDataJSON,
            @NotBlank String authenticatorData,
            @NotBlank String signature
    ) {}
}
