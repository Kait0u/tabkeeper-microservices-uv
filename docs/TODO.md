# Tabkeeper Delivery TODO

## Current position

**Verified on 2026-12-05:** `gradle cleanTest test --no-build-cache` completes successfully. User, Group, and Expense Service application tests and database-backed integration tests use per-service singleton PostgreSQL Testcontainers. Expense tests mock both Group Service and notification publication, so they require neither another microservice nor a live RabbitMQ broker. Test logs are visible in Gradle output, and JetBrains provides an **All Tests (clean, no cache)** run configuration.

**Implemented but not yet verified end to end:** core business APIs, persistence, Eureka discovery, gateway, financial workflows, notification producers/consumers, role-specific emails, RabbitMQ topology, and Bruno workflows.

**Not yet ready for submission:** discovery health reporting, runtime and notification verification, complete financial edge-case coverage, documentation, report, presentation, and final cleanup. The automated test suite is no longer the critical path; fresh-system runtime verification is.

### Effort scale

- **XS:** up to 30 minutes
- **S:** 0.5–2 hours
- **M:** 2–4 hours
- **L:** 0.5–1 day
- **XL:** 1–2 days

Estimates include ordinary debugging, not just writing code.

## P0 — Required to stabilize the project

- [x] **A1 — Fix User and Group Service test datasource configuration.**
  - **Necessity:** Required for a reliable build.
  - **Effort:** M.
  - **Done when:** Both application-context tests pass without requiring production database settings.
  - **Completed:** Both services now use a singleton PostgreSQL Testcontainer through `@ServiceConnection`. Application tests verify only context startup; separate service integration tests use per-method SQL fixtures and cleanup.

- [x] **A2 — Mock `NotificationEventPublisher` in `ExpenseServiceIntegrationTests`.**
  - **Necessity:** Prevents integration tests from depending on RabbitMQ.
  - **Effort:** S.
  - **Done when:** Expense integration tests run without a live broker.
  - **Completed:** The publisher and Group Service client are mocked. Expense persistence, balance, and repayment tests pass without RabbitMQ or Group Service.

- [ ] **A3 — Fix the discovery container health check.**
  - **Necessity:** Required for container health reporting; this is the only remaining P0 item.
  - **Effort:** S.
  - **Current evidence:** `compose.yaml` still probes with `curl`, while `infra/discovery/Dockerfile` does not install it.
  - **Done when:** `docker compose ps` reports discovery as **healthy**, using an available HTTP probe or an image that includes `curl`.

- [x] **A4 — Run the complete test suite.**
  - **Necessity:** Required before delivery.
  - **Effort:** XS.
  - **Done when:** `gradle test` completes successfully with no failures.
  - **Completed:** `gradle cleanTest test --no-build-cache` passed across all modules with fresh test execution and live logs.

## P1 — Required verification

- [ ] **B1 — Run the full REST Bruno workflow and validate notifications.**
  - **Necessity:** Required to prove the complete system works.
  - **Effort:** M.
  - **Done when:** User → group → expense → repayment → balance succeeds, with every expected email in Mailpit.

- [ ] **B2 — Verify all five notification flows end to end.**
  - **Necessity:** Required for the communication requirement.
  - **Effort:** M.
  - **Done when:** All five event types are consumed as JSON, with the correct recipient and role-specific template for each.

- [ ] **B3 — Test startup order and recovery.**
  - **Necessity:** Required for discovery/container robustness.
  - **Effort:** S.
  - **Done when:** Starting services in different orders works; restarting User, Group, or Expense Service does not break the gateway after recovery.

- [ ] **B4 — Verify RabbitMQ topology and restricted permissions.**
  - **Necessity:** Required to validate the broker configuration.
  - **Effort:** S.
  - **Done when:** All five queues exist, producers can publish, consumers can consume, and the application account cannot create/delete queues or exchanges.

- [ ] **B5 — Add focused financial correctness tests.**
  - **Necessity:** Strongly recommended because financial logic is central; “Microservices Testing” is a volunteer concept, not a required one.
  - **Effort:** L remaining.
  - **Current coverage:** Expense/allocation persistence, allocation-total validation, SQL-backed balance calculation, one FIFO repayment allocation, and remaining debt after repayment.
  - **Still missing:** The documented four-person example, reverse-debt netting, multi-allocation FIFO ordering, overpayment rollback, and concurrent repayment behavior.
  - **Done when:** Tests cover the documented four-person example, reverse netting, FIFO allocation, overpayment rollback, and concurrent repayments.

- [ ] **B6 — Verify a fresh-environment startup.**
  - **Necessity:** Required for reproducibility.
  - **Effort:** M.
  - **Done when:** From a clean configuration, the application builds, imports RabbitMQ definitions, starts services, and runs the REST workflow. No existing volumes or manually hidden state are required.

Allow **2–4 hours of additional debugging time** if B1/B2 exposes a defect in notification delivery.

## P2 — Required deliverables

- [ ] **C1 — Write the project run/build guide.**
  - **Necessity:** Required for usable source/configuration delivery.
  - **Effort:** M.
  - **Current evidence:** `README.MD` still contains only the project summary and technology list.
  - **Done when:** `README.MD` documents prerequisites, environment variables, building, startup, testing, Mailpit/RabbitMQ URLs, and troubleshooting.

- [ ] **C2 — Complete the architecture and database report.**
  - **Necessity:** Explicit PDF deliverable.
  - **Effort:** L.
  - **Current evidence:** Design notes exist under `docs/design/`, but no completed report was found.
  - **Done when:** The report covers architecture, gRPC and event flows, all schemas, balance/repayment algorithms, after-commit behavior, RabbitMQ topology, security choices, and mTLS as future work rather than an implemented feature.

- [ ] **C3 — Finalize API testing evidence.**
  - **Necessity:** Explicit PDF deliverable.
  - **Effort:** S.
  - **Current evidence:** Standalone REST/gRPC requests, ordered workflows, and workflow instructions exist under `bruno/Tabkeeper/`; a fresh full run has not yet been recorded.
  - **Done when:** Bruno collections work and instructions are included. Confirm with the teacher whether Bruno is acceptable as “scripts”; provide a Postman export or runner script only if required.

- [ ] **C4 — Prepare the presentation and demonstration.**
  - **Necessity:** Explicit PDF deliverable.
  - **Effort:** M.
  - **Current evidence:** No presentation or final demo script was found.
  - **Done when:** Slides and a demo script cover architecture, services, persistence, discovery, gateway, financial workflow, and notifications.

- [ ] **C5 — Clean the Git working state.**
  - **Necessity:** Required for a clean source package.
  - **Effort:** XS–S.
  - **Current evidence:** Pre-existing staged additions/deletions, the untracked requirements PDF, and local editor artifacts still require review. Recent test, formatting, and tooling commits are isolated from those changes.
  - **Done when:** Unrelated staged deletions/additions are reviewed and resolved; editor swap files and generated/local data are excluded.

- [ ] **C6 — Perform final acceptance verification.**
  - **Necessity:** Required before declaring completion.
  - **Effort:** M.
  - **Done when:** A fresh checkout builds, all tests pass, containers become healthy, and the Bruno workflow plus notification checks pass.

## Optional work — defer unless there is spare time

These are **not necessary for the mandatory project scope**:

| Concept | Effort | Recommendation |
|---|---:|---|
| Caching | M–L | Skip; explicitly optional in the PDF. |
| Authentication and authorization | XL | Skip; password hashing is enough for this baseline. |
| Centralized configuration | L | Skip. |
| Circuit breakers/advanced resilience | L | Skip. |
| Distributed tracing | L | Skip. |
| mTLS | XL | Document as future work, not as implemented. |
| Load balancing | M | Skip; current first-instance discovery is adequate for the baseline. |
| Kubernetes and autoscaling | XL | Skip; Compose satisfies containerization. |
| Additional unit/integration coverage | L | Add only if time remains after required verification. |

## Evaluated schedule

1. **First:** A3 — close the only remaining build/runtime-stability blocker and confirm discovery becomes healthy.
2. **Next:** B1 and B2 together in one running stack, capturing Mailpit evidence for all five events; then B3 and B4 while that stack is available.
3. **Reproducibility:** B6 and C1 together so the run guide is validated against a genuinely fresh environment; capture C3 evidence during the successful workflow.
4. **Deliverables:** C2 and C4 remain substantial required work. Add B5 if time permits because it targets the highest-risk business logic, not because it is mandatory.
5. **Finally:** C5 and C6 — resolve the working state and repeat acceptance from a fresh checkout. Do not treat the current green tests as final acceptance.

**Estimated remaining effort:** approximately **2–4 focused workdays for the mandatory scope**, plus **0.5–1 day** for the full B5 financial test matrix. Keep the additional **2–4 hours of debugging contingency** for notification defects. The largest remaining deliverable is the detailed report; the immediate technical priority is A3 followed by the combined B1/B2 runtime verification.
