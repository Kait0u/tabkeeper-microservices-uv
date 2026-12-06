# Tabkeeper — Remaining Work

## Selected development work

Keep the current REST-to-gRPC gateway; no gateway-framework migration.

- [ ] **#8 Authentication and Authorization — For Volunteers:** agree on the identity/token approach; implement authentication and enforce permissions using authenticated identity rather than request-supplied user IDs.
- [ ] **#7 Centralized Configuration — For Volunteers:** centralize shared/service configuration and demonstrate supported configuration changes without redeployment; keep secrets out of tracked configuration.
- [ ] **Traceability — supports #10 and #14:** correlate requests, events, and logs across REST, gRPC, and RabbitMQ; preserve correlation through notification processing.
- [ ] **Caching — optional within Required #2:** choose suitable lookup/calculation caches, define expiry/invalidation, and test freshness; avoid stale authorization decisions or financial results.
- [ ] **#14 Monitoring and Logging — For Volunteers:** build on existing logs/Dozzle with useful service metrics and dashboards; verify that logs are correlated and exclude secrets.
- [ ] **#10 Distributed Tracing — For Volunteers:** instrument REST, gRPC, and RabbitMQ flows and demonstrate an end-to-end trace in a tracing backend.
- [ ] **#17 Security Best Practices — For Volunteers (last planned extra):** add TLS for the public API and internal token-bearing connections; decide certificate provisioning and trust configuration before implementation. mTLS is not yet agreed.
- [ ] Document each addition, its configuration, and a reproducible verification scenario in the README/report.

## Finish and submit

- [ ] Run the application in Compose; demonstrate Eureka registration, REST gateway calls, gRPC communication, persistence, and RabbitMQ notification consumption. Fix any failures.
- [ ] Check the implemented email flows in Mailpit before demonstrating them.
- [ ] Finish `README.MD`: prerequisites, environment variables, RabbitMQ definitions setup, build/run/test commands, and service URLs.
- [ ] Finalize the individual-service API testing collections/scripts and their usage instructions; confirm whether the existing Bruno format is acceptable.
- [ ] Write the report using the checklist below.
- [ ] Prepare the presentation and a short working demonstration.
- [ ] Review remaining Git changes and package the source/configuration without secrets, editor artifacts, or local data.

## Report checklist

Based on the assignment PDF (page 5) and the teacher’s answer in `documentation_reqs.txt`: standard student-project documentation focused on the microservice architecture, implementation, usage, and testing.

- [ ] Introduce the application’s purpose and implemented scope.
- [ ] Describe the architecture and each microservice’s responsibilities; include an architecture diagram.
- [ ] Explain service communication: REST gateway, Eureka discovery, synchronous gRPC, and asynchronous RabbitMQ events/queues.
- [ ] Describe the implemented processes: users, groups/invitations, expenses, repayments/balances, and notifications; illustrate the main flows.
- [ ] Explain the selected technologies and design choices.
- [ ] Describe implementation details: database ownership/schema, financial calculations, and notification publication/consumption.
- [ ] Explain how to configure, build, start, and use the application; reuse or reference the README.
- [ ] Describe how to test individual services and the full workflow, including the automated tests and example results.
- [ ] Distinguish implemented features from limitations and possible future improvements.

## Optional — natural “For Volunteers” extensions

- [ ] **#11 Event-Driven Architecture:** demonstrate and document the existing RabbitMQ event flows.
- [ ] **#13 Microservices Testing:** expand financial tests for reverse netting, multi-expense FIFO, overpayment rollback, and concurrency.
- [ ] **#15 API Versioning:** document the existing REST `/api/v1` and protobuf `v1` compatibility policy.
- [ ] **#14 Monitoring and Logging:** demonstrate existing logs/Dozzle; add metrics monitoring if desired.
- [ ] **#12 Load Balancing:** replace first-instance gRPC selection and demonstrate calls across two replicas.
- [ ] **#9 Resilience and Fault Tolerance:** add bounded deadlines/circuit breaking and demonstrate dependency failure handling.

Caching is explicitly optional in the PDF. Full User CRUD remains outside the agreed Tabkeeper scope, although the tutorial’s page 14 asks for it.
