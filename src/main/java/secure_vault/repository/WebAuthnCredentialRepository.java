package secure_vault.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import secure_vault.entity.WebAuthnCredential;

import java.util.List;
import java.util.Optional;

public interface WebAuthnCredentialRepository extends JpaRepository<WebAuthnCredential, Long> {
    Optional<WebAuthnCredential> findByCredentialId(String credentialId);
    List<WebAuthnCredential> findByUserIdOrderByCreatedAtDesc(Long userId);
    Optional<WebAuthnCredential> findByIdAndUserId(Long id, Long userId);
}
