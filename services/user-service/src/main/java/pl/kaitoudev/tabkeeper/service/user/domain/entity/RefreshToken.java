package pl.kaitoudev.tabkeeper.service.user.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** Retains only a SHA-256 digest so used tokens remain recognizable for replay detection. */
@Entity
@Table(name = "refresh_tokens")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class RefreshToken {
  /** Digest of a high-entropy opaque bearer credential; plaintext is never stored. */
  @Id
  @Column(name = "token_hash", length = 64)
  private String tokenHash;

  /** Rotation family protected by the session's database lock. */
  @Column(name = "session_id", nullable = false)
  private UUID sessionId;

  /** Whether this token has already been exchanged. */
  @Column(nullable = false)
  private boolean consumed;

  /** Creates an unused digest entry for a login session. */
  public RefreshToken(String tokenHash, UUID sessionId) {
    this.tokenHash = tokenHash;
    this.sessionId = sessionId;
  }

  /** Marks this credential as exchanged while retaining its digest for replay detection. */
  public void consume() {
    consumed = true;
  }
}
