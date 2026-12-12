# Distributed tracing

## 1. Purpose

One user action passes through several services. For example, creating an expense involves the
gateway, Expense, Group, RabbitMQ, Notification and User. Each service writes its own logs, so
without tracing there is nothing that connects those lines to one another.

Tracing gives the whole action one ID. It shows which services took part, in what order, how
long each step took, and links the log lines of all services.

This covers two items of the project plan: traceability (correlating requests, events and logs)
and distributed tracing.

## 2. Concepts

| Term | Meaning |
|---|---|
| Span | The record of one timed operation in one service: name, start, end, status, attributes |
| Trace | All spans that share one trace ID |
| Trace ID | Random 32-character hexadecimal ID, created by the first service that handles the action |
| Span ID | ID of a single span; each span also records its parent's ID, which forms a tree |
| Context propagation | Passing the trace ID and parent span ID to the next service |
| Backend | The program that receives, stores and displays spans |
| OTLP | OpenTelemetry Protocol, the standard format used to send spans |

The IDs travel in a `traceparent` header (W3C Trace Context):

```text
traceparent: 00-4bf92f3577b34da6a3ce929d0e0e4736-00f067aa0ba902b7-01
             version - trace ID - parent span ID - sampled flag
```

A service that receives this header continues the trace. A service that receives none creates a
new trace ID, which for API requests is the gateway.

## 3. Technology choices

| Part | Choice |
|---|---|
| Instrumentation | Micrometer Observation and Micrometer Tracing, integrated with Spring Boot 4.1 |
| Tracer | OpenTelemetry |
| Dependency | `spring-boot-starter-opentelemetry` (version managed by Spring Boot) |
| Transport | OTLP over HTTP |
| Backend | Jaeger 2.23.0, all-in-one container |

Backends considered:

| Backend | Assessment |
|---|---|
| Jaeger (chosen) | One container with collector, storage and UI; accepts OTLP, so switching backends later is easy |
| Zipkin | Equally easy to run, older, and Spring pairs it with a different tracer and format by default |
| Grafana Tempo | Stores traces only and also needs Grafana and more configuration |

## 4. Architecture

```text
Client ──REST──▶ Gateway ──gRPC──▶ User / Group / Expense
                                          │
                                          │ RabbitMQ event
                                          ▼
                                     Notification ──gRPC──▶ User / Group

Gateway, User, Group, Expense, Notification ──OTLP/HTTP :4318──▶ Jaeger ──▶ UI :16686
```

Spans are sent in the background, directly from each service to Jaeger. Discovery and Config
Server are not instrumented.

## 5. Context propagation

| Hop | Where the trace context travels | How it is enabled |
|---|---|---|
| Incoming REST at the gateway | HTTP header | Automatic |
| Outgoing gRPC | gRPC metadata | `ObservationGrpcClientInterceptor` attached to each channel |
| Incoming gRPC | gRPC metadata | Automatic |
| RabbitMQ publish | Message header | `spring.rabbitmq.template.observation-enabled` |
| RabbitMQ consume | Message header | `spring.rabbitmq.listener.simple.observation-enabled` |

### Outgoing gRPC channels

The application builds its channels itself with `ManagedChannelBuilder`, because the addresses
come from Eureka. Spring only instruments channels that it creates, so each channel attaches the
interceptor bean explicitly:

```java
ManagedChannelBuilder.forAddress(host, port)
    .intercept(observationInterceptor)
    .usePlaintext()
    .build();
```

This is done in six client configuration classes:

| Caller | Calls |
|---|---|
| Gateway | User, Group, Expense |
| Expense | Group |
| Notification | User, Group |

A new channel must do the same, otherwise the receiving service starts a separate trace.

### Machine authentication is not linked

`ServiceTokenClient`, which fetches machine tokens, deliberately does not attach the
interceptor. Service-to-service authentication is not part of the user's action, and keeping
that channel free of shared interceptors avoids exposing machine secrets to them.

User Service still traces every incoming gRPC call, so a token fetch appears as its own
single-span `AuthService/AuthenticateService` trace.

## 6. Configuration

Settings are served by Config Server (see [configuration.md](configuration.md)).

### All services: `infra/config-server/config/application.yaml`

| Setting | Value | Reason |
|---|---|---|
| `management.tracing.sampling.probability` | `1.0` | Record every request. The default is 10% |
| `management.opentelemetry.tracing.export.otlp.endpoint` | `http://jaeger:4318/v1/traces` | Destination. Override with `OTLP_TRACING_ENDPOINT` |
| `spring.rabbitmq.template.observation-enabled` | `true` | Trace publishing |
| `spring.rabbitmq.listener.simple.observation-enabled` | `true` | Trace consuming |
| `management.otlp.metrics.export.enabled` | `true` | The starter also exports metrics, which go to Prometheus (see [monitoring.md](monitoring.md)) |
| `management.observations.enable.spring.security` | `false` | Hides internal security-filter spans |
| `management.observations.enable.tasks.scheduled` | `false` | Hides the 5-second gRPC discovery tasks |

### Gateway only: `infra/config-server/config/tabkeeper-gateway.yaml`

| Setting | Value | Reason |
|---|---|---|
| `management.observations.enable.http.client.requests` | `false` | Eureka heartbeats and registry fetches made up most of the recorded traces |

This also hides any other outgoing HTTP call from the gateway. If one is added and should be
traced, this setting needs to be revisited.

### Compose

```yaml
jaeger:
  image: cr.jaegertracing.io/jaegertracing/jaeger:2.23.0
  ports: [ "127.0.0.1:16686:16686" ]
```

- Only the UI is published, and only to the local machine and has no login.
- Port 4318 is reachable by the services on the Compose network and is not published.
- Services do not depend on Jaeger. If it is down, requests still work and their traces are lost.

### Tests

Tests do not read Config Server, so each `application-test.yaml` turns metrics export off to
avoid connection errors. Trace export is not set up in `@SpringBootTest` tests.

## 7. Log correlation

The gateway and four services use the same `logback-spring.xml` pattern, which includes the
trace ID:

```text
%d{HH:mm:ss.SSS} [%thread] %highlight(%-5level) [%X{traceId:-}] %cyan(%logger{36}) - %msg%n
```

Example from one trace, shortened, across two services:

```text
14:04:09.439 [...] INFO  [ae5d133e12bea9bb91f2983c52abb4ad] ...UserService - UserCreated: ...
14:04:10.317 [...] INFO  [ae5d133e12bea9bb91f2983c52abb4ad] ...UserNotificationListener - Received UserCreated event ...
```

Lines that belong to no request, such as startup and scheduled tasks, show `[]`.

## 8. What a trace contains

| Span type | Name example | Recorded attributes include |
|---|---|---|
| REST request | `http post /api/v1/expenses` | method, URI template, URL path, status, outcome |
| gRPC call (one span per side) | `tabkeeper.group.v1.GroupService/GetGroup` | service, method, status code, peer address |
| RabbitMQ send | `tabkeeper.events/expense.created send` | destination, routing key |
| RabbitMQ receive | `expense.created receive` | queue, listener, delivery tag |

Request and message bodies and authorization headers were not among the recorded attributes.
URL paths do contain resource IDs.

### Example: creating an expense

```text
gateway       http post /api/v1/expenses                 3126 ms
gateway         ExpenseService/CreateExpense (call)      2929 ms
expense           ExpenseService/CreateExpense           1573 ms
expense             GroupService/GetGroup (call)           55 ms
group                 GroupService/GetGroup                25 ms
expense             GroupService/GetGroup (call)           13 ms
group                 GroupService/GetGroup                 8 ms
expense             expense.created send                   11 ms
notification          expense.created receive             119 ms
notification            GroupService/GetGroup (call)       27 ms
group                     GroupService/GetGroup            11 ms
notification            UserService/GetUser (call)         10 ms
user                      UserService/GetUser               6 ms
notification            UserService/GetUser (call)         11 ms
user                      UserService/GetUser               8 ms
```

These are timings from a local run on a freshly started stack, not a performance benchmark.

## 9. Usage and demonstration

1. Build and start:

   ```sh
   gradle bootJar
   docker compose up -d --build
   ```

2. Run the Bruno workflow (see [the collection guide](../bruno/Tabkeeper/README.md)).
3. Open `http://localhost:16686`, choose the service `tabkeeper-gateway`, and search.
4. Open a `http post /api/v1/expenses` trace. Expand it to see every service involved.
5. Copy its trace ID and search for it in Dozzle (`http://localhost:9999`) or in the logs:

   ```sh
   docker compose logs | grep <trace-id>
   ```

## 10. Verification results

Checked on the Compose deployment after running the Bruno workflow:

- 26 API requests each produced a single connected trace, with no failed spans.
- Traces crossed REST, gRPC and RabbitMQ, including the notification service's lookups.
- Creating expenses and repayments involved all five services. Invitations involved four.
- Log lines, including those of the gRPC logging interceptors, carried the trace ID.
- No `ERROR` lines in the five services.
- After the gateway filter was added, no new Eureka traces appeared in about 110 seconds.
- The automated tests passed.

## 11. Limitations and possible improvements

- Traces are kept in memory and are lost when Jaeger restarts. Persistence would need a Jaeger
  configuration file with a storage backend such as Badger, and a volume.
- Span transport and the Jaeger UI use plain HTTP without authentication.
- Sampling 100% suits a demonstration. A busy system would sample a fraction.
- Database queries and email delivery have no spans of their own. Their time is part of the
  enclosing span.
- Metrics and dashboards are covered separately in [monitoring.md](monitoring.md).
