package pl.kaitoudev.tabkeeper.service.notification.listeners;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.Test;
import pl.kaitoudev.tabkeeper.event.expense.ExpenseCreatedEvent;
import pl.kaitoudev.tabkeeper.event.expense.ExpenseParticipant;
import pl.kaitoudev.tabkeeper.event.expense.RepaymentCreatedEvent;
import pl.kaitoudev.tabkeeper.service.notification.client.model.UserContactDetails;
import pl.kaitoudev.tabkeeper.service.notification.email.NotificationTitles;
import pl.kaitoudev.tabkeeper.service.notification.email.renderer.ExpenseTemplateRenderer;
import pl.kaitoudev.tabkeeper.service.notification.service.NotificationContactResolver;
import pl.kaitoudev.tabkeeper.service.notification.service.NotificationService;

/** Verifies who receives which e-mail when expense and repayment events arrive. */
@Slf4j
class ExpenseNotificationListenerTest {

  private static final UUID GROUP_ID = UUID.randomUUID();
  private static final String GROUP_NAME = "Trip";
  private static final UserContactDetails ALICE =
      new UserContactDetails(UUID.randomUUID(), "Alice", "alice@example.com");
  private static final UserContactDetails BOB =
      new UserContactDetails(UUID.randomUUID(), "Bob", "bob@example.com");
  private static final Map<UUID, UserContactDetails> CONTACTS =
      Map.of(ALICE.userId(), ALICE, BOB.userId(), BOB);

  private final NotificationService notificationService = mock(NotificationService.class);
  private final ExpenseTemplateRenderer renderer = mock(ExpenseTemplateRenderer.class);
  private final NotificationContactResolver resolver = mock(NotificationContactResolver.class);
  private final ExpenseNotificationListener listener =
      new ExpenseNotificationListener(notificationService, renderer, resolver);

  /** The payer gets one receipt, every other participant one allocation e-mail, nobody twice. */
  @Test
  void expenseCreatedSendsReceiptToPayerAndAllocationToOtherParticipantsOnly() {
    log.info("Alice pays, Alice and Bob are participants.");
    ExpenseCreatedEvent event =
        ExpenseCreatedEvent.builder()
            .groupId(GROUP_ID)
            .payingUserId(ALICE.userId())
            .amount(new BigDecimal("100.00"))
            .currency("USD")
            .participants(
                List.of(
                    ExpenseParticipant.of(ALICE.userId(), new BigDecimal("60.00")),
                    ExpenseParticipant.of(BOB.userId(), new BigDecimal("40.00"))))
            .build();
    when(resolver.resolveGroupName(GROUP_ID)).thenReturn(GROUP_NAME);
    when(resolver.resolveUsers(any())).thenReturn(CONTACTS);
    when(renderer.renderExpenseCreatedForPayerEmail(event, GROUP_NAME, CONTACTS))
        .thenReturn("payer-html");
    when(renderer.renderExpenseCreatedEmail(event, GROUP_NAME, CONTACTS, BOB.userId()))
        .thenReturn("participant-html");

    listener.handleExpenseCreated(event);

    verify(notificationService)
        .sendNotification(ALICE.email(), NotificationTitles.EXPENSE_CREATED, "payer-html");
    verify(notificationService)
        .sendNotification(BOB.email(), NotificationTitles.EXPENSE_CREATED, "participant-html");
    verifyNoMoreInteractions(notificationService);
  }

  /** The repayer and the recipient each get their own version of the repayment e-mail. */
  @Test
  void repaymentCreatedSendsOneEmailToRepayerAndOneToRecipient() {
    log.info("Bob repays Alice.");
    RepaymentCreatedEvent event =
        RepaymentCreatedEvent.builder()
            .groupId(GROUP_ID)
            .repayingUserId(BOB.userId())
            .recipientUserId(ALICE.userId())
            .amount(new BigDecimal("10.00"))
            .currency("USD")
            .build();
    when(resolver.resolveGroupName(GROUP_ID)).thenReturn(GROUP_NAME);
    when(resolver.resolveUsers(any())).thenReturn(CONTACTS);
    when(renderer.renderRepaymentCreatedForRepayerEmail(event, GROUP_NAME, ALICE.displayName()))
        .thenReturn("repayer-html");
    when(renderer.renderRepaymentCreatedEmail(
            eq(event), eq(GROUP_NAME), eq(BOB.displayName()), eq(ALICE.displayName())))
        .thenReturn("recipient-html");

    listener.handleRepaymentCreated(event);

    verify(notificationService)
        .sendNotification(BOB.email(), NotificationTitles.REPAYMENT_CREATED, "repayer-html");
    verify(notificationService)
        .sendNotification(ALICE.email(), NotificationTitles.REPAYMENT_CREATED, "recipient-html");
    verifyNoMoreInteractions(notificationService);
  }
}
