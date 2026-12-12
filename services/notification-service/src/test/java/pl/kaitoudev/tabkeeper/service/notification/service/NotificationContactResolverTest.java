package pl.kaitoudev.tabkeeper.service.notification.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.Test;
import pl.kaitoudev.tabkeeper.service.notification.client.GroupDirectory;
import pl.kaitoudev.tabkeeper.service.notification.client.UserDirectory;
import pl.kaitoudev.tabkeeper.service.notification.client.model.GroupContactDetails;
import pl.kaitoudev.tabkeeper.service.notification.client.model.UserContactDetails;

/** Verifies how the resolver looks up the users and groups mentioned in events. */
@Slf4j
class NotificationContactResolverTest {

  private static final UUID ALICE_ID = UUID.randomUUID();
  private static final UUID BOB_ID = UUID.randomUUID();
  private static final UUID GROUP_ID = UUID.randomUUID();

  private final UserDirectory userDirectory = mock(UserDirectory.class);
  private final GroupDirectory groupDirectory = mock(GroupDirectory.class);
  private final NotificationContactResolver resolver =
      new NotificationContactResolver(groupDirectory, userDirectory);

  /** A user mentioned twice is looked up once, and the order of the identifiers is kept. */
  @Test
  void resolveUsersLooksUpEachDistinctUserOnceAndKeepsOrder() {
    log.info("Resolving users [Alice, Bob, Alice].");
    UserContactDetails alice = new UserContactDetails(ALICE_ID, "Alice", "alice@example.com");
    UserContactDetails bob = new UserContactDetails(BOB_ID, "Bob", "bob@example.com");
    when(userDirectory.getUser(ALICE_ID)).thenReturn(alice);
    when(userDirectory.getUser(BOB_ID)).thenReturn(bob);

    Map<UUID, UserContactDetails> contacts =
        resolver.resolveUsers(List.of(ALICE_ID, BOB_ID, ALICE_ID));

    assertThat(contacts).containsOnlyKeys(ALICE_ID, BOB_ID);
    assertThat(contacts.keySet()).containsExactly(ALICE_ID, BOB_ID);
    verify(userDirectory, times(1)).getUser(ALICE_ID);
  }

  /** The group name is taken from the group directory. */
  @Test
  void resolveGroupNameReturnsTheNameOfTheGroup() {
    log.info("Resolving the name of group {}.", GROUP_ID);
    when(groupDirectory.getGroup(GROUP_ID)).thenReturn(new GroupContactDetails(GROUP_ID, "Trip"));

    assertThat(resolver.resolveGroupName(GROUP_ID)).isEqualTo("Trip");
  }
}
