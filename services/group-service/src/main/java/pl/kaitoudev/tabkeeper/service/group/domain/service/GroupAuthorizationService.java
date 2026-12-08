package pl.kaitoudev.tabkeeper.service.group.domain.service;

import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import pl.kaitoudev.tabkeeper.shared.security.exception.ForbiddenOperationException;

/** Evaluates group permissions using explicit verified user IDs, not request-supplied identity. */
@Service
@RequiredArgsConstructor
public class GroupAuthorizationService {
  private final GroupService groupService;

  /** Requires membership, including the owner's membership. */
  public void requireMember(UUID groupId, UUID userId) {
    if (!groupService.checkMembership(groupId, userId)) {
      throw new ForbiddenOperationException();
    }
  }

  /** Restricts invitation creation to the group's owner. */
  public void requireOwner(UUID groupId, UUID userId) {
    if (!groupService.checkOwnership(groupId, userId)) {
      throw new ForbiddenOperationException();
    }
  }
}
