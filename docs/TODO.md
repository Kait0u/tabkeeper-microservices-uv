# Tabkeeper - Remaining Work

## Selected development work

Keep the current REST-to-gRPC gateway, with no gateway-framework migration.

- [x] **#8 Authentication and Authorization — For Volunteers:** implemented and deployed user JWT authentication, rotating refresh sessions/logout, machine-token authentication/renewal, incoming gRPC enforcement, and resource/actor authorization. See [authentication.md](authentication.md).
- [x] **#7 Centralized Configuration — For Volunteers:** implemented and deployed Spring Cloud Config Server for the gateway and four services, with secrets kept out of the served files. Verified that a central log-level change applies on service restart, without a rebuild. There is no live refresh. See [configuration.md](configuration.md).
- [x] **Traceability — supports #10 and #14:** a shared trace ID now correlates requests, events, and service logs across REST, gRPC, and RabbitMQ, including notification processing. See [tracing.md](tracing.md).
- [x] **Caching — optional within Required #2:** implemented and deployed short-lived Caffeine caches for Notification Service user/group lookups. Authorization and financial results are not cached. Jaeger showed lookups in one workflow run falling from 10 to 3. See [caching.md](caching.md).
- [x] **#14 Monitoring and Logging — For Volunteers:** implemented and deployed Prometheus and Grafana with a 10-panel dashboard (traffic, errors, latency, RabbitMQ, cache, JVM). Logs are correlated by trace ID and were audited: no secrets, and email addresses replaced by a placeholder. See [monitoring.md](monitoring.md).
- [x] **#10 Distributed Tracing — For Volunteers:** implemented and deployed Micrometer Tracing with OpenTelemetry and Jaeger; verified end-to-end traces from the Bruno workflow. See [tracing.md](tracing.md).
- [x] **#17 Security Best Practices — For Volunteers (last planned extra):** implemented and deployed HTTPS-only access to the gateway with a locally generated certificate authority, verified with certificate checking enabled in Bruno. Encryption between services and the other hardening steps are recorded below as future directions. See [https.md](https.md).
- [ ] Document each addition, its configuration, and a reproducible verification scenario in the README/report.

## Finish and submit

- [x] Rebuild and deploy the authenticated application in Compose; verify startup/health, manually exercise the workflow, and inspect service logs. Observed Group/Expense RPC completions succeeded, machine tokens renewed, and notification logs reported successful email sends.
- [x] Fix and deploy gRPC channel cleanup on replacement and application shutdown. Startup logs confirm placeholder cleanup without new channel-leak entries observed so far.
- [ ] Record a reproducible demonstration of Eureka registration, REST gateway calls, gRPC communication, persistence, and RabbitMQ notification consumption.
- [ ] Check the implemented email flows in Mailpit before demonstrating them.
- [ ] Finish `README.MD`: prerequisites, environment variables, RabbitMQ definitions setup, build/run/test commands, and service URLs.
- [x] Update REST and individual-service gRPC Bruno requests and usage instructions, including complete 26-step workflows with separate Alice/Bob sessions, identity switching, refresh, and logout. See [the collection guide](../bruno/Tabkeeper/README.md).
- [ ] Confirm whether the existing Bruno format is acceptable for submission.
- [ ] Write the report using the checklist below.
- [ ] Prepare the presentation and a short working demonstration.
- [ ] Review remaining Git changes and package the source/configuration without secrets, editor artifacts, or local data.

## Report checklist

Based on the assignment PDF (page 5) and the teacher’s answer in `documentation_reqs.txt`: standard student-project documentation focused on the microservice architecture, implementation, usage, and testing.

- [ ] Introduce the application’s purpose and implemented scope.
- [ ] Describe the architecture and each microservice’s responsibilities, including an architecture diagram.
- [ ] Explain service communication: REST gateway, Eureka discovery, synchronous gRPC, and asynchronous RabbitMQ events/queues.
- [ ] Describe the implemented processes: users, groups/invitations, expenses, repayments/balances, and notifications, with illustrations of the main flows.
- [ ] Explain the selected technologies and design choices.
- [ ] Describe implementation details: database ownership/schema, financial calculations, and notification publication/consumption.
- [ ] Explain user/machine authentication, receiver-owned RPC grants, resource permissions, refresh/logout semantics, and the HS256/plaintext-transport limitations, and reference [authentication.md](authentication.md).
- [ ] Explain how to configure, build, start, and use the application, reusing or referencing the README.
- [ ] Describe how to test individual services and the full workflow, including the automated tests and example results.
- [ ] Distinguish implemented features from limitations and possible future improvements.
- [ ] Mention the future expansion directions below without presenting them as implemented features or submission commitments.

## Existing extension evidence to document

- [ ] **#11 Event-Driven Architecture:** demonstrate and document the existing RabbitMQ event flows.
- [ ] **#15 API Versioning:** document the existing REST `/api/v1` and protobuf `v1` compatibility policy.
- [ ] **#14 Monitoring and Logging:** prepare the demonstration: the Grafana dashboard during a Bruno run, a deliberate failure, and logs in Dozzle correlated by trace ID.

## Future expansion directions - documentation only

Mention these as possible improvements in the submission documentation/report. They are
not immediate work, submission blockers, or additional implementation commitments.
The selected development work above remains the agreed implementation plan.

- **Authentication hardening:** login/machine-auth rate limiting, expired refresh-session cleanup, and dedicated authorization/replay/concurrency test coverage.
- **Stronger identity isolation:** asymmetric JWT signing and key rotation to avoid distributing signing capability to every verifier.
- **Encryption between services:** TLS for the gRPC servers and clients, including the machine-token exchange and forwarded user tokens. Certificate names would need a name override because services are reached through registered names.
- **Mutual service authentication:** consider mTLS after encrypting internal traffic. Provisioning and trust management would need a separate decision.
- **Network exposure:** bind the database, RabbitMQ, gRPC, Eureka and Dozzle ports to `127.0.0.1`, and add authentication to Dozzle, Prometheus and Eureka.
- **Certificate management:** password-protected keys, automated renewal, and a certificate valid for real host names.
- **Configuration hardening:** authentication and TLS for Config Server, which currently relies on network isolation.
- **Live configuration refresh:** apply supported changes without restarting services.
- **Trace persistence:** keep Jaeger traces across restarts with a storage backend and a volume.
- **Standardized service clients:** share the gRPC discovery/channel setup, then provide reusable client modules that expose one complete record per response, from which callers take what they need. Not planned before submission.
- **Cache improvements:** event-based invalidation, visible hit/miss statistics, and verification of expiry.
- **Monitoring improvements:** alerting, metrics for databases and the RabbitMQ broker, central log storage, and linking Grafana to Jaeger traces.
- **#13 Microservices Testing:** broaden financial edge-case, concurrency, and end-to-end failure coverage.
- **#12 Load Balancing:** replace first-instance gRPC selection with replica-aware balancing.
- **#9 Resilience and Fault Tolerance:** build on existing deadlines and token-cache fallback with circuit breaking and dependency-outage scenarios, without automatically retrying financial writes.

Caching is explicitly optional in the PDF. Full User CRUD remains outside the agreed Tabkeeper scope, although the tutorial’s page 14 asks for it.
