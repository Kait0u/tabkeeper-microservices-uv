package pl.kaitoudev.tabkeeper.service.user.domain.repository;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import pl.kaitoudev.tabkeeper.service.user.domain.entity.RefreshToken;

/** Stores token digests and resolves the session to lock before loading token state. */
public interface RefreshTokenRepository extends JpaRepository<RefreshToken, String> {
  /** Loads only the family ID, avoiding stale token entity state before the session lock. */
  @Query("select token.sessionId from RefreshToken token where token.tokenHash = :hash")
  Optional<UUID> findSessionIdByHash(@Param("hash") String hash);
}
