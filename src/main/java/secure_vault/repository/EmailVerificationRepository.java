package secure_vault.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import secure_vault.entity.EmailVerification;

import java.util.Optional;

public interface EmailVerificationRepository extends JpaRepository<EmailVerification, Long> {
    Optional<EmailVerification> findByTokenHash(String tokenHash);
}
