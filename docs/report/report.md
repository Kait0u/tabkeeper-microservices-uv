# Tabkeeper

## 1. Solution Architecture

### 1.1. Purpose and Scope

### 1.2. Architecture Diagram

### 1.3. Technologies and Design Choices

### 1.4. Communication and Process Flows

#### Event-driven notifications

Tabkeeper combines synchronous gRPC calls with asynchronous RabbitMQ events. User, Group,
and Expense Service publish facts about completed business operations; Notification Service
consumes these facts independently and resolves recipients, renders role-specific templates,
and sends email over SMTP. Mailpit captures email in the development environment.

| Producer | Routing key / queue | Event |
|---|---|---|
| User Service | `user.created` | User created |
| Group Service | `groupinvite.created` | Invitation created |
| Group Service | `groupinvite.accepted` | Invitation accepted |
| Expense Service | `expense.created` | Expense created |
| Expense Service | `repayment.created` | Repayment created |

Events are serialized as JSON using the shared messaging configuration and sent through
the `tabkeeper.events` exchange. Broker definitions provision the durable queues and bindings.
Producers and the consumer use a restricted application account rather than provisioning
topology themselves.

```mermaid
sequenceDiagram
    participant Client
    participant Gateway
    participant Business as User / Group / Expense Service
    participant DB as Service database
    participant MQ as RabbitMQ
    participant Notification as Notification Service
    participant Mail as SMTP / Mailpit
    Client->>Gateway: REST operation
    Gateway->>Business: gRPC request
    Business->>DB: Persist business operation
    DB-->>Business: Commit
    Business->>MQ: Publish JSON event
    Business-->>Gateway: Operation result
    Gateway-->>Client: HTTP response
    MQ->>Notification: Deliver event
    Note over Notification: Resolve contacts through gRPC when needed
    Notification->>Mail: Send rendered email
```

For transactional operations, publication is registered for execution after database commit;
without an active transaction it happens after repository persistence. This avoids publishing
an event for a rolled-back operation, but is not a transactional outbox: a broker failure
after commit can leave a persisted operation without its notification. The diagram shows
the successful transactional path, not an atomic database-and-broker transaction.

This implements the event-driven architecture concept listed as **For Volunteers #1,
item 11** in the assignment.

## 2. User Service

### 2.1. Responsibilities and API

### 2.2. Database Structure

### 2.3. Core Logic

### 2.4. Integrations

## 3. Group Service

### 3.1. Responsibilities and API

### 3.2. Database Structure

### 3.3. Core Logic

### 3.4. Integrations

## 4. Expense Service

### 4.1. Responsibilities and API

### 4.2. Database Structure

### 4.3. Expense Creation and Debt Evaluation

An expense records who paid and each participant's share. All shares must add up to the
expense amount; amounts have exactly two decimal places and use the group's currency.
The payer and participants must belong to the group.

Creating an expense persists immutable history, not mutable debt rows. Balance evaluation
replays expenses and repayments in their shared group-local sequence order. For each
nonzero share belonging to someone other than the payer:

1. Treat the participant as debtor and the payer as creditor.
2. Cancel any existing debt in the reverse direction, oldest fragments first.
3. If any share remains, append a debt fragment identifying the originating expense.

Only opposite obligations between the same two people are netted; this does not optimize
multi-person debt chains. The payer's own share creates no debt.

### 4.4. Repayment Allocation and Debt Evaluation

A repayment first reconstructs the current debts by replaying the existing history.
It then consumes only the repayer-to-recipient debt fragments, oldest first (FIFO).
The response identifies the originating expenses and the amount applied to each.
A repayment exceeding that directed debt is rejected rather than creating reverse credit.
Historical repayment allocations are reconstructed by replay, not stored as mutable settlements.

```mermaid
flowchart TD
    Start["Load expenses and repayments for one group"] --> Order["Merge by group-local sequence"]
    Order --> Next{"Next history item?"}
    Next -->|Expense| Shares["For each participant share"]
    Shares --> Skip{"Payer's own share or zero?"}
    Skip -->|Yes| More{"More shares?"}
    Skip -->|No| Offset["Consume reverse debt fragments FIFO"]
    Offset --> Remainder{"Share remains?"}
    Remainder -->|Yes| Append["Append participant-to-payer debt fragment"]
    Remainder -->|No| More
    Append --> More
    More -->|Yes| Shares
    More -->|No| Next
    Next -->|Repayment| Consume["Consume repayer-to-recipient fragments FIFO"]
    Consume --> Excess{"Repayment amount remains?"}
    Excess -->|No| Allocations["Record reconstructed origin allocations"]
    Allocations --> Next
    Excess -->|Yes| Invalid["Invalid stored history"]
    Next -->|End| Candidate{"New repayment requested?"}
    Candidate -->|No| Summary["Sum remaining fragments by debtor and creditor"]
    Candidate -->|Yes| Apply["Apply candidate to reconstructed fragments FIFO"]
    Apply --> Overpayment{"Candidate exceeds directed debt?"}
    Overpayment -->|Yes| Reject["Reject and roll back transaction"]
    Overpayment -->|No| Persist["Persist repayment and return allocations"]
```

### 4.5. Transactions and Concurrency

Expense and repayment writes lock the local `expense_groups` coordination row and allocate
from the same sequence. Repayment validation and persistence occur within that transaction.
A rejected repayment rolls back its sequence allocation as well as preventing repayment
persistence. Replay operates on temporary in-memory fragments; it does not modify old expenses.

### 4.6. Integrations

## 5. Notification Service

### 5.1. Responsibilities and Events

### 5.2. Recipient Resolution and Email Rendering

### 5.3. Integrations

## 6. API Gateway

### 6.1. Public API

#### API versioning

The public REST API uses a major-version prefix: `/api/v1/users`, `/api/v1/groups`,
`/api/v1/invitations`, `/api/v1/expenses`, and `/api/v1/repayments`. Internal protobuf
contracts also use versioned `v1` package namespaces. These versions identify API contracts,
not the application build version. Only version 1 is currently implemented.

The compatibility policy is to keep existing version-1 operations and field meanings stable.
Additive protobuf changes must use new field numbers; removed field numbers and names
must be reserved rather than reused. Breaking changes require an explicitly new major
contract/version rather than silently changing version 1. REST additions must preserve
existing request/response behavior for existing clients.

Versioned routes and protobuf namespaces provide the starting structure; there is no
demonstrated version-1-to-version-2 migration or automated compatibility gate.
This addresses **For Volunteers #2, item 15 — API Versioning**.

### 6.2. Request Routing and Error Handling

The gateway is the public REST entry point and forwards business operations as gRPC calls.
Client configuration resolves service instances through Eureka and uses their advertised
gRPC ports; gRPC status errors are mapped to HTTP responses.

This serves the gateway role required by the assignment (section 4). Unlike the tutorial's
Spring Cloud Gateway HTTP `lb://` routes, Tabkeeper uses controller/client-based
REST-to-gRPC translation. It currently selects the first discovered instance, so this is
discovery-based forwarding, not multi-instance load balancing.

### 6.3. Integrations

## 7. Discovery and Supporting Infrastructure

### 7.1. Eureka

### 7.2. RabbitMQ

### 7.3. Docker Compose

## 8. Usage and Testing

### 8.1. Configuration, Build, and Startup

### 8.2. Example Workflow

### 8.3. Automated and API Testing

#### Financial algorithm showcase

Run the logged PostgreSQL integration test:

```sh
gradle :services:expense-service:cleanTest :services:expense-service:test --tests '*RoadTripExampleTests' --no-build-cache
```

The test uses SQL cleanup before and after the scenario, mocks Group Service membership
and notification publication, and calls the real Expense Service against PostgreSQL.
It asserts the entire balance after each step, so unexpected extra debts also fail the test.
This is a service/database test, not an end-to-end notification or gateway test.

For a manual API demonstration, create Alice, Bob, Celine, and Don, create a USD group,
and add all four members using the supplied invitation workflow. Submit the following
operations through the expense/repayment requests and inspect the group balance after
each step. Shares are explicit allocations, not automatically calculated by the service.

In the table, `Celine → Bob 15.00` means Celine owes Bob 15.00 USD.

| Step | Operation and shares (USD) | Complete expected balance |
|---|---|---|
| 0 | Start with no expenses. | No debts. |
| 1 | Bob pays 60.00 for gas; each person's share is 15.00. | Alice → Bob 15.00; Celine → Bob 15.00; Don → Bob 15.00. |
| 2 | Alice pays 50.00 for food: Alice 10.00, Bob 15.00, Celine 15.00, Don 10.00. | Celine → Bob 15.00; Don → Bob 15.00; Celine → Alice 15.00; Don → Alice 10.00. |
| 3 | Celine pays 10.00 for photos: Celine 5.00, Don 5.00. | Celine → Bob 15.00; Don → Bob 15.00; Celine → Alice 15.00; Don → Alice 10.00; Don → Celine 5.00. |
| 4 | Don pays 8.00 for ice cream; each person's share is 2.00. | Celine → Bob 15.00; Don → Bob 13.00; Celine → Alice 15.00; Don → Alice 8.00; Don → Celine 3.00. |
| 5 | Alice pays another 20.00 for a meal: Alice 5.00, Celine 15.00. | Celine → Bob 15.00; Don → Bob 13.00; Celine → Alice 30.00; Don → Alice 8.00; Don → Celine 3.00. |
| 6 | Celine reports her repayment of 20.00 to Alice. | Celine → Bob 15.00; Don → Bob 13.00; Celine → Alice 10.00; Don → Alice 8.00; Don → Celine 3.00. |
| 7 | Celine attempts another repayment of 10.01 to Alice. | Rejected: exceeds the remaining debt by 0.01. All balances stay as in step 6. |

Step 2 demonstrates full reverse-debt cancellation: Alice's gas debt and Bob's food debt
cancel each other. Step 4 demonstrates partial reverse-debt cancellation.
Step 6 must return two allocations in order: **15.00 to the food expense from step 2,
then 5.00 to the meal expense from step 5**. After step 7, there must still be five
expenses, one repayment, and next sequence 7. Retrieving the successful repayment
must reconstruct the same FIFO allocations.

### 8.4. Test Results

On 2026-12-05, the financial showcase passed against a PostgreSQL Testcontainer.
The complete Expense Service test suite and Spotless check also passed:

```sh
gradle :services:expense-service:cleanTest :services:expense-service:test :services:expense-service:spotlessCheck --no-build-cache --console=plain
```

These results verify service/database behavior, not the full containerized gateway,
RabbitMQ, and email delivery path.
