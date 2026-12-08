package pl.kaitoudev.tabkeeper.service.expense.domain.service;

import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import pl.kaitoudev.tabkeeper.service.expense.client.GroupGrpcClient;
import pl.kaitoudev.tabkeeper.service.expense.domain.model.GroupDetails;
import pl.kaitoudev.tabkeeper.shared.security.exception.ForbiddenOperationException;

/** Applies user scoping independently of Expense Service's broad machine snapshot permission. */
@Service
@RequiredArgsConstructor
public class ExpenseAuthorizationService {
  private final GroupGrpcClient groupGrpcClient;

  /** Verifies the requesting human against the live group membership snapshot. */
  public void requireMember(UUID groupId, UUID userId) {
    GroupDetails group = groupGrpcClient.getGroup(groupId);

    if (!group.isMember(userId)) {
      throw new ForbiddenOperationException();
    }
  }
}
