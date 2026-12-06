package Repository;

import Model.RefreshToken;
import Model.Usuario;
import jakarta.persistence.LockModeType;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

public interface RefreshTokenRepository extends JpaRepository<RefreshToken, Long> {
    Optional<RefreshToken> findByTokenHash(String tokenHash);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<RefreshToken> findForUpdateByTokenHash(String tokenHash);

    List<RefreshToken> findByUsuarioAndRevokedAtIsNull(Usuario usuario);

    List<RefreshToken> findByExpiresAtBeforeOrRevokedAtBefore(LocalDateTime expiresBefore, LocalDateTime revokedBefore);

    void deleteByUsuario(Usuario usuario);
}
