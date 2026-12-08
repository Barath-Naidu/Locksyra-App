package secure_vault.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import secure_vault.entity.PasswordResetToken;

import java.util.Optional;

public interface PasswordResetTokenRepository extends JpaRepository<PasswordResetToken, Long> {
    Optional<PasswordResetToken> findByTokenHash(String tokenHash);
}
