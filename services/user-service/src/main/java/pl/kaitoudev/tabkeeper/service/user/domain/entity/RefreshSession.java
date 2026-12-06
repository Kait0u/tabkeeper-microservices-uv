package pl.kaitoudev.tabkeeper.service.user.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** Represents one independently revocable login session and its absolute expiry. */
@Entity
@Table(name = "refresh_sessions")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class RefreshSession {
  /** Unique session/family identifier. */
  @Id private UUID id;

  /** User whose credentials created this session. */
  @Column(name = "user_id", nullable = false)
  private UUID userId;

  /** Absolute expiry, never extended by refresh. */
  @Column(name = "expires_at", nullable = false)
  private Instant expiresAt;

  /** Revocation timestamp, or null while active. */
  @Column(name = "revoked_at")
  private Instant revokedAt;

  /** Creates an independent login session for the given user. */
  public RefreshSession(UUID userId, Instant expiresAt) {
    this.id = UUID.randomUUID();
    this.userId = userId;
    this.expiresAt = expiresAt;
  }

  /** Revokes the entire rotation family, including its latest refresh token. */
  public void revoke(Instant now) {
    if (revokedAt == null) {
      revokedAt = now;
    }
  }

  /** Determines whether this session can issue another access token. */
  public boolean isActive(Instant now) {
    return revokedAt == null && now.isBefore(expiresAt);
  }
}
