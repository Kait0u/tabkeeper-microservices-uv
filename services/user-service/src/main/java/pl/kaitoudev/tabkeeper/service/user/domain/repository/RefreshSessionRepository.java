package pl.kaitoudev.tabkeeper.service.user.domain.repository;

import jakarta.persistence.LockModeType;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import pl.kaitoudev.tabkeeper.service.user.domain.entity.RefreshSession;

/** Persists sessions and serializes refresh/logout within each rotation family. */
public interface RefreshSessionRepository extends JpaRepository<RefreshSession, UUID> {
  /** Locks the session before inspecting or mutating any of its refresh tokens. */
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select session from RefreshSession session where session.id = :id")
  Optional<RefreshSession> findByIdForUpdate(@Param("id") UUID id);
}
