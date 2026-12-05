package pl.kaitoudev.tabkeeper.service.group;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.jdbc.Sql;
import pl.kaitoudev.tabkeeper.service.group.domain.service.GroupService;

@SpringBootTest(properties = "spring.grpc.server.port=0")
class GroupServiceIntegrationTests extends AbstractTestcontainersTest {
  private static final UUID SEEDED_GROUP_ID =
      UUID.fromString("11111111-1111-1111-1111-111111111111");
  private static final UUID SEEDED_OWNER_ID =
      UUID.fromString("22222222-2222-2222-2222-222222222222");

  @Autowired private GroupService groupService;

  @Test
  @Sql(
      scripts = {"classpath:sql/group/cleanup.sql", "classpath:sql/group/check-membership.sql"},
      executionPhase = Sql.ExecutionPhase.BEFORE_TEST_METHOD)
  @Sql(
      scripts = "classpath:sql/group/cleanup.sql",
      executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
  void checkMembershipReturnsTrueForSeededOwner() {
    assertThat(groupService.checkMembership(SEEDED_GROUP_ID, SEEDED_OWNER_ID)).isTrue();
  }
}
