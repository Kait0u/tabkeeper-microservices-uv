package pl.kaitoudev.tabkeeper.service.expense.domain.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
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
import pl.kaitoudev.tabkeeper.service.expense.domain.exception.InvalidExpenseException;
import pl.kaitoudev.tabkeeper.service.expense.domain.model.DirectedDebt;
import pl.kaitoudev.tabkeeper.service.expense.domain.model.GroupBalanceResult;
import pl.kaitoudev.tabkeeper.service.expense.domain.model.GroupDetails;
import pl.kaitoudev.tabkeeper.service.expense.domain.model.RepaymentDetails;
import pl.kaitoudev.tabkeeper.service.expense.domain.repository.ExpenseAllocationRepository;
import pl.kaitoudev.tabkeeper.service.expense.domain.repository.ExpenseGroupRepository;
import pl.kaitoudev.tabkeeper.service.expense.domain.repository.ExpenseRepository;
import pl.kaitoudev.tabkeeper.service.expense.domain.repository.RepaymentRepository;

/** Verifies expense and repayment behavior against the real PostgreSQL schema. */
@SpringBootTest(
    properties = {
      "eureka.client.enabled=false",
      "spring.cloud.discovery.enabled=false",
      "spring.grpc.server.port=0"
    })
@Sql(
    scripts = "classpath:sql/expense/cleanup.sql",
    executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
class ExpenseServiceIntegrationTests extends AbstractTestcontainersTest {
  private static final UUID GROUP_ID = UUID.fromString("11111111-1111-1111-1111-111111111111");
  private static final UUID PAYING_USER_ID =
      UUID.fromString("22222222-2222-2222-2222-222222222222");
  private static final UUID EXPENSE_ID = UUID.fromString("33333333-3333-3333-3333-333333333333");
  private static final UUID PARTICIPANT_ID =
      UUID.fromString("44444444-4444-4444-4444-444444444444");

  @Autowired private ExpenseService expenseService;
  @Autowired private ExpenseRepository expenseRepository;
  @Autowired private ExpenseAllocationRepository expenseAllocationRepository;
  @Autowired private ExpenseGroupRepository expenseGroupRepository;
  @Autowired private RepaymentRepository repaymentRepository;
  @MockitoBean private GroupGrpcClient groupGrpcClient;
  @MockitoBean private NotificationEventPublisher notificationEventPublisher;

  /** Creates the group snapshot expected by every expense-service test. */
  @BeforeEach
  void setUp() {
    when(groupGrpcClient.getGroup(GROUP_ID))
        .thenReturn(new GroupDetails(GROUP_ID, "USD", Set.of(PAYING_USER_ID, PARTICIPANT_ID)));
  }

  /** Persists an expense and its shares while allocating the first group-local sequence. */
  @Test
  void createExpensePersistsExpenseAndAllocationsWithGroupSequence() {
    Expense expense =
        expenseService.createExpense(
            GROUP_ID,
            PAYING_USER_ID,
            new BigDecimal("30.00"),
            "USD",
            List.of(allocation(PAYING_USER_ID, "10.00"), allocation(PARTICIPANT_ID, "20.00")));

    assertThat(expense.getId()).isNotNull();
    assertThat(expense.getSequence()).isEqualTo(1L);
    assertThat(expenseRepository.findById(expense.getId())).isPresent();
    assertThat(expenseAllocationRepository.findAll())
        .hasSize(2)
        .allSatisfy(
            allocation -> {
              assertThat(allocation.getExpense().getId()).isEqualTo(expense.getId());
              assertThat(allocation.getAmount().scale()).isEqualTo(2);
            });
    assertThat(expenseGroupRepository.findById(GROUP_ID))
        .hasValueSatisfying(group -> assertThat(group.getNextSequence()).isEqualTo(2L));
  }

  /** Rejects unbalanced allocations without creating an expense or a coordination row. */
  @Test
  void createExpenseRejectsAllocationsThatDoNotTotalExpenseAmount() {
    assertThatThrownBy(
            () ->
                expenseService.createExpense(
                    GROUP_ID,
                    PAYING_USER_ID,
                    new BigDecimal("30.00"),
                    "USD",
                    List.of(allocation(PAYING_USER_ID, "10.00"))))
        .isInstanceOf(InvalidExpenseException.class)
        .hasMessageContaining("must total the expense amount");

    assertThat(expenseRepository.count()).isZero();
    assertThat(expenseAllocationRepository.count()).isZero();
    assertThat(expenseGroupRepository.existsById(GROUP_ID)).isFalse();
  }

  /** Calculates a directed balance from an expense inserted through a SQL fixture. */
  @Test
  @Sql(
      scripts = {"classpath:sql/expense/cleanup.sql", "classpath:sql/expense/group-balance.sql"},
      executionPhase = Sql.ExecutionPhase.BEFORE_TEST_METHOD)
  @Sql(
      scripts = "classpath:sql/expense/cleanup.sql",
      executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
  void getGroupBalanceUsesSqlExpenseHistory() {
    GroupBalanceResult result = expenseService.getGroupBalance(GROUP_ID);

    assertThat(result.balances()).hasSize(1);
    DirectedDebt balance = result.balances().getFirst();
    assertThat(balance.participants().debtorId()).isEqualTo(PARTICIPANT_ID);
    assertThat(balance.participants().creditorId()).isEqualTo(PAYING_USER_ID);
    assertThat(balance.remainingAmount()).isEqualByComparingTo("20.00");
  }

  /** Applies a repayment to the SQL-seeded obligation and returns its origin allocation. */
  @Test
  @Sql(
      scripts = {"classpath:sql/expense/cleanup.sql", "classpath:sql/expense/create-repayment.sql"},
      executionPhase = Sql.ExecutionPhase.BEFORE_TEST_METHOD)
  @Sql(
      scripts = "classpath:sql/expense/cleanup.sql",
      executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
  void createRepaymentUsesSqlHistoryAndFifoAllocation() {
    RepaymentDetails details =
        expenseService.createRepayment(
            GROUP_ID,
            PARTICIPANT_ID,
            PAYING_USER_ID,
            new BigDecimal("8.00"),
            "USD",
            PARTICIPANT_ID);

    assertThat(details.repayment().getSequence()).isEqualTo(2L);
    assertThat(details.allocations()).hasSize(1);
    assertThat(details.allocations().getFirst().originExpenseId()).isEqualTo(EXPENSE_ID);
    assertThat(details.allocations().getFirst().appliedAmount()).isEqualByComparingTo("8.00");
    assertThat(repaymentRepository.findAll()).hasSize(1);

    GroupBalanceResult remainingBalance = expenseService.getGroupBalance(GROUP_ID);
    assertThat(remainingBalance.balances().getFirst().remainingAmount())
        .isEqualByComparingTo("12.00");
  }

  /** Creates a participant share with an exact two-decimal amount. */
  private static ExpenseAllocation allocation(UUID userId, String amount) {
    return ExpenseAllocation.builder().userId(userId).amount(new BigDecimal(amount)).build();
  }
}
