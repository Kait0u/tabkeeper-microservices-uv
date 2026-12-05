package pl.kaitoudev.tabkeeper.service.user;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.jdbc.Sql;
import pl.kaitoudev.tabkeeper.service.user.domain.entity.User;
import pl.kaitoudev.tabkeeper.service.user.domain.service.UserService;

@SpringBootTest(properties = "spring.grpc.server.port=0")
class UserServiceIntegrationTests extends AbstractTestcontainersTest {
  private static final UUID SEEDED_USER_ID =
      UUID.fromString("11111111-1111-1111-1111-111111111111");

  @Autowired private UserService userService;

  @Test
  @Sql(
      scripts = {"classpath:sql/user/cleanup.sql", "classpath:sql/user/get-user-by-id.sql"},
      executionPhase = Sql.ExecutionPhase.BEFORE_TEST_METHOD)
  @Sql(
      scripts = "classpath:sql/user/cleanup.sql",
      executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
  void getUserByIdReturnsSeededUser() {
    Optional<User> user = userService.getUserById(SEEDED_USER_ID);

    assertThat(user).isPresent();
    assertThat(user.get().getId()).isEqualTo(SEEDED_USER_ID);
    assertThat(user.get().getEmail()).isEqualTo("test.user@example.com");
    assertThat(user.get().getDisplayName()).isEqualTo("Test User");
  }
}
