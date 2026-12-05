package pl.kaitoudev.tabkeeper.service.expense.domain.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.jdbc.Sql;
import pl.kaitoudev.tabkeeper.publisher.NotificationEventPublisher;
import pl.kaitoudev.tabkeeper.service.expense.AbstractTestcontainersTest;
import pl.kaitoudev.tabkeeper.service.expense.client.GroupGrpcClient;
import pl.kaitoudev.tabkeeper.service.expense.domain.entity.Expense;
import pl.kaitoudev.tabkeeper.service.expense.domain.entity.ExpenseAllocation;
import pl.kaitoudev.tabkeeper.service.expense.domain.exception.InvalidRepaymentException;
import pl.kaitoudev.tabkeeper.service.expense.domain.model.GroupDetails;
import pl.kaitoudev.tabkeeper.service.expense.domain.model.RepaymentDetails;
import pl.kaitoudev.tabkeeper.service.expense.domain.repository.ExpenseGroupRepository;
import pl.kaitoudev.tabkeeper.service.expense.domain.repository.ExpenseRepository;
import pl.kaitoudev.tabkeeper.service.expense.domain.repository.RepaymentRepository;

/** Demonstrates financial history using the four-person road-trip example from the report. */
@Slf4j
@SpringBootTest(
    properties = {
      "eureka.client.enabled=false",
      "spring.cloud.discovery.enabled=false",
      "spring.grpc.server.port=0"
    })
class RoadTripExampleTests extends AbstractTestcontainersTest {
  @Autowired private ExpenseService expenseService;
  @Autowired private ExpenseRepository expenseRepository;
  @Autowired private ExpenseGroupRepository expenseGroupRepository;
  @Autowired private RepaymentRepository repaymentRepository;
  @MockitoBean private GroupGrpcClient groupGrpcClient;
  @MockitoBean private NotificationEventPublisher notificationEventPublisher;

  /** Follows expenses, reverse-debt cancellation, FIFO repayment, and rejected overpayment. */
  @Test
  @Sql(scripts = "classpath:sql/expense/cleanup.sql")
  @Sql(
      scripts = "classpath:sql/expense/cleanup.sql",
      executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
  void roadTripExplainsDebtNettingFifoAndOverpaymentRollback() {
    UUID groupId = UUID.randomUUID();
    UUID alice = UUID.randomUUID();
    UUID bob = UUID.randomUUID();
    UUID celine = UUID.randomUUID();
    UUID don = UUID.randomUUID();
    String currency = "USD";

    when(groupGrpcClient.getGroup(groupId))
        .thenReturn(new GroupDetails(groupId, currency, Set.of(alice, bob, celine, don)));

    log.info("Step 0: An empty group has no debts.");
    assertThat(expenseService.getGroupBalance(groupId).balances()).isEmpty();
    assertThat(expenseService.getGroupBalance(groupId).currency()).isEqualTo(currency);

    log.info("Step 1: Bob pays 60.00 for gas; each person consumes 15.00.");
    expenseService.createExpense(
        groupId,
        bob,
        new BigDecimal("60.00"),
        currency,
        List.of(
            share(alice, "15.00"),
            share(bob, "15.00"),
            share(celine, "15.00"),
            share(don, "15.00")));
    assertThat(expenseService.getGroupBalance(groupId).balances())
        .extracting(
            debt -> debt.participants().debtorId(),
            debt -> debt.participants().creditorId(),
            debt -> debt.remainingAmount().toPlainString())
        .containsExactlyInAnyOrder(
            tuple(alice, bob, "15.00"), tuple(celine, bob, "15.00"), tuple(don, bob, "15.00"));

    log.info("Step 2: Alice pays 50.00 for food. Her gas debt cancels Bob's food debt.");
    Expense food =
        expenseService.createExpense(
            groupId,
            alice,
            new BigDecimal("50.00"),
            currency,
            List.of(
                share(alice, "10.00"),
                share(bob, "15.00"),
                share(celine, "15.00"),
                share(don, "10.00")));
    assertThat(expenseService.getGroupBalance(groupId).balances())
        .extracting(
            debt -> debt.participants().debtorId(),
            debt -> debt.participants().creditorId(),
            debt -> debt.remainingAmount().toPlainString())
        .containsExactlyInAnyOrder(
            tuple(celine, bob, "15.00"), tuple(don, bob, "15.00"),
            tuple(celine, alice, "15.00"), tuple(don, alice, "10.00"));

    log.info("Step 3: Celine pays 10.00 for photos, split equally with Don.");
    expenseService.createExpense(
        groupId,
        celine,
        new BigDecimal("10.00"),
        currency,
        List.of(share(celine, "5.00"), share(don, "5.00")));
    assertThat(expenseService.getGroupBalance(groupId).balances())
        .extracting(
            debt -> debt.participants().debtorId(),
            debt -> debt.participants().creditorId(),
            debt -> debt.remainingAmount().toPlainString())
        .containsExactlyInAnyOrder(
            tuple(celine, bob, "15.00"),
            tuple(don, bob, "15.00"),
            tuple(celine, alice, "15.00"),
            tuple(don, alice, "10.00"),
            tuple(don, celine, "5.00"));

    log.info("Step 4: Don pays 8.00 for ice cream; everyone's 2.00 share reduces his debts.");
    expenseService.createExpense(
        groupId,
        don,
        new BigDecimal("8.00"),
        currency,
        List.of(
            share(alice, "2.00"), share(bob, "2.00"), share(celine, "2.00"), share(don, "2.00")));
    assertThat(expenseService.getGroupBalance(groupId).balances())
        .extracting(
            debt -> debt.participants().debtorId(),
            debt -> debt.participants().creditorId(),
            debt -> debt.remainingAmount().toPlainString())
        .containsExactlyInAnyOrder(
            tuple(celine, bob, "15.00"),
            tuple(don, bob, "13.00"),
            tuple(celine, alice, "15.00"),
            tuple(don, alice, "8.00"),
            tuple(don, celine, "3.00"));

    log.info("Step 5: Alice pays another 20.00: her share is 5.00 and Celine's is 15.00.");
    Expense secondMeal =
        expenseService.createExpense(
            groupId,
            alice,
            new BigDecimal("20.00"),
            currency,
            List.of(share(alice, "5.00"), share(celine, "15.00")));
    assertThat(expenseService.getGroupBalance(groupId).balances())
        .extracting(
            debt -> debt.participants().debtorId(),
            debt -> debt.participants().creditorId(),
            debt -> debt.remainingAmount().toPlainString())
        .containsExactlyInAnyOrder(
            tuple(celine, bob, "15.00"),
            tuple(don, bob, "13.00"),
            tuple(celine, alice, "30.00"),
            tuple(don, alice, "8.00"),
            tuple(don, celine, "3.00"));

    log.info("Step 6: Celine repays Alice 20.00: food gets 15.00, then the second meal gets 5.00.");
    RepaymentDetails repayment =
        expenseService.createRepayment(
            groupId, celine, alice, new BigDecimal("20.00"), currency, celine);
    assertThat(repayment.allocations())
        .extracting(
            allocation -> allocation.originExpenseId(),
            allocation -> allocation.appliedAmount().toPlainString())
        .containsExactly(tuple(food.getId(), "15.00"), tuple(secondMeal.getId(), "5.00"));
    assertThat(expenseService.getGroupBalance(groupId).balances())
        .extracting(
            debt -> debt.participants().debtorId(),
            debt -> debt.participants().creditorId(),
            debt -> debt.remainingAmount().toPlainString())
        .containsExactlyInAnyOrder(
            tuple(celine, bob, "15.00"),
            tuple(don, bob, "13.00"),
            tuple(celine, alice, "10.00"),
            tuple(don, alice, "8.00"),
            tuple(don, celine, "3.00"));

    log.info("Step 7: Another 10.01 repayment is rejected: only 10.00 is owed to Alice.");
    assertThatThrownBy(
            () ->
                expenseService.createRepayment(
                    groupId, celine, alice, new BigDecimal("10.01"), currency, celine))
        .isInstanceOf(InvalidRepaymentException.class)
        .hasMessageContaining("exceeds the outstanding debt by 0.01");
    assertThat(expenseService.getGroupBalance(groupId).balances())
        .extracting(
            debt -> debt.participants().debtorId(),
            debt -> debt.participants().creditorId(),
            debt -> debt.remainingAmount().toPlainString())
        .containsExactlyInAnyOrder(
            tuple(celine, bob, "15.00"),
            tuple(don, bob, "13.00"),
            tuple(celine, alice, "10.00"),
            tuple(don, alice, "8.00"),
            tuple(don, celine, "3.00"));
    assertThat(expenseRepository.count()).isEqualTo(5L);
    assertThat(repaymentRepository.count()).isEqualTo(1L);
    assertThat(expenseGroupRepository.findById(groupId))
        .hasValueSatisfying(group -> assertThat(group.getNextSequence()).isEqualTo(7L));
    assertThat(expenseService.getRepayment(groupId, repayment.repayment().getId()))
        .hasValueSatisfying(
            history -> assertThat(history.allocations()).isEqualTo(repayment.allocations()));
  }

  /** Creates an explicit participant share; no automatic split is performed. */
  private ExpenseAllocation share(UUID participant, String amount) {
    return ExpenseAllocation.builder().userId(participant).amount(new BigDecimal(amount)).build();
  }
}
