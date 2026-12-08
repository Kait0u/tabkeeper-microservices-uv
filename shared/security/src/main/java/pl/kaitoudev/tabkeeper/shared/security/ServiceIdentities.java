package pl.kaitoudev.tabkeeper.shared.security;

/** Defines the machine identities referenced by internal RPC access policies. */
public final class ServiceIdentities {
  /** Expense Service's machine identity, separate from any user requesting an expense. */
  public static final String EXPENSE_SERVICE = "expense-service";

  /** Notification Service's machine identity for background contact and group lookups. */
  public static final String NOTIFICATION_SERVICE = "notification-service";

  /** Prevents construction of this constants class. */
  private ServiceIdentities() {}
}
