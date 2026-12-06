package pl.kaitoudev.tabkeeper.service.user.domain.repository;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import pl.kaitoudev.tabkeeper.service.user.domain.entity.User;

public interface UserRepository extends JpaRepository<User, UUID> {

  /** Loads an account and credentials using the database's case-insensitive email semantics. */
  @EntityGraph(attributePaths = "credentials")
  Optional<User> findByEmailIgnoreCase(String email);

  User findFirstByCredentialsId(UUID id);

  boolean existsByCredentialsId(UUID id);

  boolean existsByEmail(String email);
}
