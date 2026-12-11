# Monitoring and logging

## 1. Purpose and scope

Three kinds of observability data answer different questions:

| Kind | Question | Where it lives | Document |
|---|---|---|---|
| Traces | What happened to this one request, step by step? | Jaeger | [tracing.md](tracing.md) |
| **Metrics** | How is the system behaving overall: how busy, how slow, how many failures? | Prometheus and Grafana | this document |
| **Logs** | What did a service write while handling something? | Container output, viewed in Dozzle | this document |

This document covers the metrics stack, the dashboard, how logs are viewed and correlated, and
what was done to keep personal data and secrets out of the logs.

## 2. Concepts

| Term | Meaning |
|---|---|
| Metric | A number measured over time, for example "requests handled so far" |
| Counter | A metric that only increases, such as a request count |
| Gauge | A metric that goes up and down, such as memory in use |
| Histogram | A counter split into duration buckets ("under 50 ms", "under 100 ms"...), which allows percentiles to be estimated |
| Label | A tag on a metric, such as `job="tabkeeper-gateway"` or `status="503"` |
| `job` | The label identifying which service a value came from |
| OTLP | OpenTelemetry Protocol, the format in which metrics are sent |
| Push / scrape | Push: the service sends its metrics. Scrape: the monitoring system fetches them from the service |
| PromQL | Prometheus's query language |
| `rate()` | Turns a counter into "per second" |
| p95 | The time within which 95% of requests finished |

## 3. Architecture

```text
gateway ─┐
user    ─┤  push OTLP over HTTP every 10 s
group   ─┼────────────────────────────────▶ Prometheus ◀──── Grafana ◀──── browser
expense ─┤  prometheus:9090                  (stores)        (draws)       :3000
notif.  ─┘

containers ──stdout──▶ Docker ──▶ Dozzle :9999 (live log viewer)
```

| Component | Image | Host address | Storage |
|---|---|---|---|
| Prometheus | `prom/prometheus:v3.13.7` (the 3.13 long-term-support line) | `127.0.0.1:9095` | named volume `tabkeeper_prometheus_data`, 15 days of history (the default) |
| Grafana | `grafana/grafana:13.4.0` | `127.0.0.1:3000` | none; everything is provisioned from files |
| Dozzle | `amir20/dozzle:main-alpine` | `0.0.0.0:9999` | none |

Prometheus is published on host port 9095 because 9090 is used by User Service. Containers reach
it as `prometheus:9090`.

## 4. How metrics reach Prometheus

### Push instead of scrape

Prometheus normally *scrapes*: it visits each service's HTTP metrics endpoint. User, Group,
Expense and Notification serve only gRPC (or nothing), so there is no such endpoint. Instead each
service **pushes** its metrics.

The exporter already shipped with the tracing starter (`spring-boot-starter-opentelemetry`), so
no new application dependency was needed. Prometheus accepts pushes when started with
`--web.enable-otlp-receiver`, on the path `/api/v1/otlp/v1/metrics`.

### Settings

In `infra/config-server/config/application.yaml`, shared by all services (see
[configuration.md](configuration.md)):

```yaml
management:
  metrics:
    distribution:
      percentiles-histogram:
        "[http.server.requests]": true
        "[grpc.server]": true
        "[spring.rabbit.listener]": true
  otlp:
    metrics:
      export:
        enabled: true
        url: ${OTLP_METRICS_ENDPOINT:http://prometheus:9090/api/v1/otlp/v1/metrics}
        step: 10s
```

| Setting | Effect |
|---|---|
| `enabled: true` | Turns the exporter on |
| `url` | Where to push; override with `OTLP_METRICS_ENDPOINT` |
| `step: 10s` | Push interval; the default is 60 s, which makes a demonstration sluggish |
| `percentiles-histogram` | Records duration buckets for REST requests, incoming gRPC calls and RabbitMQ listeners. Without them only averages exist, and percentiles cannot be calculated |

Prometheus uses the service name (`spring.application.name`) as the `job` label, for example
`job="tabkeeper-gateway"`.

### What is measured automatically

Spring Boot and Micrometer produce all of these without application code:

- JVM memory, garbage collection, threads, CPU and uptime;
- REST requests handled by the gateway;
- incoming and outgoing gRPC calls, from the same instrumentation used for tracing;
- RabbitMQ publishing and listening;
- Caffeine cache hits and misses in Notification Service, enabled by `recordStats` (see
  [caching.md](caching.md)).

### Tests

Tests do not read Config Server, so each `application-test.yaml` sets
`management.otlp.metrics.export.enabled: false` to avoid connection errors.

## 5. Prometheus

Defined in `compose.yaml`:

```yaml
prometheus:
  image: "prom/prometheus:v3.13.7"
  command:
    - "--config.file=/etc/prometheus/prometheus.yml"
    - "--storage.tsdb.path=/prometheus"
    - "--web.enable-otlp-receiver"
  ports: [ "127.0.0.1:9095:9090" ]
  volumes:
    - ./docker/prometheus/prometheus.yml:/etc/prometheus/prometheus.yml:ro
    - tabkeeper_prometheus_data:/prometheus
```

- Setting `command` replaces the image's default arguments, so the config and storage flags are
  repeated.
- The receiver is off by default because Prometheus has no authentication.
- `docker/prometheus/prometheus.yml` lists no scrape targets. Its one setting,
  `storage.tsdb.out_of_order_time_window: 30m`, accepts samples that arrive slightly late.
- The UI at `http://localhost:9095` can run any query directly.

## 6. Grafana

Grafana is configured entirely by files, so the setup is part of the repository:

```text
docker/grafana/
├── provisioning/
│   ├── datasources/prometheus.yaml   where the data is
│   ├── dashboards/dashboards.yaml    where dashboard files are
│   ├── plugins/.gitkeep              required by Grafana, unused
│   └── alerting/.gitkeep             required by Grafana, unused
└── dashboards/
    ├── tabkeeper.json                the dashboard
    └── .gitkeep
```

Grafana expects all four provisioning folders; with any missing it logs errors. The `.gitkeep`
files let Git keep the empty ones, and Grafana skips them with a harmless warning.

| File | Content |
|---|---|
| `datasources/prometheus.yaml` | A data source with fixed `uid: prometheus`, URL `http://prometheus:9090`, `access: proxy` (Grafana's server queries Prometheus, not the browser), `timeInterval: 10s` (matches the push interval) and `editable: false` |
| `dashboards/dashboards.yaml` | A file provider that loads everything in `/var/lib/grafana/dashboards` into a folder named `Tabkeeper` |

In `compose.yaml` both directories are mounted read-only. The login is the user `admin` with the
password from the `GRAFANA_ADMIN_PASSWORD` variable, which Compose requires and which belongs in
the ignored `.env` file.

Because the dashboard is provisioned, changes made in the browser are not saved. Edit the JSON
file; Grafana reloads it within about 10 seconds.

## 7. Dashboard

`http://localhost:3000` → Dashboards → Tabkeeper → Tabkeeper. It refreshes every 10 seconds and
shows the last 15 minutes by default.

| # | Panel | Type | Query (shortened) | Notes |
|---|---|---|---|---|
| 1 | Services reporting | stat | `count(count by (job) (count_over_time(process_uptime_milliseconds[30s])))` | Services that pushed in the last 30 s. Green at 5, red below |
| 2 | REST requests per second | graph | `sum by (outcome) (rate(http_server_requests_milliseconds_count{job="tabkeeper-gateway", uri!~"/actuator.*"}[…]))` | Health checks excluded |
| 3 | gRPC calls per second | graph | `sum by (job) (rate(grpc_server_milliseconds_count[…]))` | Calls received, per service |
| 4 | Server errors per second | graph | gateway 5xx, plus `grpc_client_milliseconds_count` with a failure status code | See below |
| 5 | REST latency (p95) | graph | `histogram_quantile(0.95, sum by (le) (rate(http_server_requests_milliseconds_bucket…)))` | Gateway |
| 6 | gRPC latency (p95) | graph | `histogram_quantile(0.95, sum by (job, le) (rate(grpc_server_milliseconds_bucket…)))` | Per service |
| 7 | RabbitMQ events processed | stat | `sum by (messaging_destination_name) (spring_rabbit_listener_milliseconds_count)` | Total since Notification started, per queue |
| 8 | Cache hit ratio | stat | `sum by (cache) (cache_gets_total{result="hit"}) / sum by (cache) (cache_gets_total)` | Since Notification started |
| 9 | JVM heap used | graph | `sum by (job) (jvm_memory_used_bytes{area="heap"})` | Per service |
| 10 | CPU usage | graph | `sum by (job) (process_cpu_usage)` | Per service |

`[…]` is Grafana's `$__rate_interval`, a window chosen from the 10-second data interval.

### The error panel

It combines two views:

- **HTTP 5xx** at the gateway, drawn as zero when there are none.
- **Failed gRPC calls as seen by the caller** with status `UNKNOWN`, `INTERNAL`, `UNAVAILABLE`,
  `UNIMPLEMENTED`, `DEADLINE_EXCEEDED` or `DATA_LOSS`.

The caller's view is used because a service that is down cannot report its own failures. Normal
refusals such as `NOT_FOUND` or `PERMISSION_DENIED` are not counted as errors.

### Reading the graphs

- Per-second panels show *change*. The first occurrence of an event may not appear, because a
  counter that appears already at 1 has not visibly risen. This is why the RabbitMQ panel shows
  totals instead.
- A graph is empty until there is traffic. Run the Bruno workflow to populate it.
- Counts restart when a service restarts; the totals in panels 7 and 8 are per service run.

### Metric names

Prometheus renames OpenTelemetry metrics: dots become underscores and units are appended, so the
Micrometer meter `http.server.requests` is stored as
`http_server_requests_milliseconds_count`, `…_sum` and `…_bucket`. Useful labels:

| Metric family | Labels |
|---|---|
| `http_server_requests_*` | `method`, `uri` (the route template), `status`, `outcome`, `exception` |
| `grpc_server_*`, `grpc_client_*` | `rpc_service`, `rpc_method`, `grpc_status_code`, `error` |
| `spring_rabbit_listener_*` | `messaging_destination_name` (the queue), `spring_rabbit_listener_id` |
| `cache_gets_total` | `cache`, `result` (`hit` or `miss`) |

## 8. Logs

### Viewing

Services write to standard output, which Docker keeps. **Dozzle** shows them live in the browser
at `http://localhost:9999`. It lists only containers carrying the label
`dev.tabkeeper.logs=true`: the gateway, discovery and the four services. Logs are not stored
centrally or searchable across time; they last as long as the container.

### Correlation

Every log line carries the trace ID of the request it belongs to, in brackets after the level
(see [tracing.md](tracing.md)):

```text
14:04:09.439 [grpc-default-executor-0] INFO  [ae5d133e12bea9bb91f2983c52abb4ad] ...UserService - UserCreated: ...
14:04:10.317 [RabbitListenerEndpointContainer#4-1] INFO  [ae5d133e12bea9bb91f2983c52abb4ad] ...UserNotificationListener - Received UserCreated event ...
```

Searching Dozzle or `docker compose logs | grep <trace-id>` returns the lines of every service
that took part. Lines outside a request, such as startup, show empty brackets.

### Personal data: email addresses

The audit found that email addresses were logged in two places: User Service when a user is
created, and Notification Service whenever it sends mail. Because Dozzle has no login and listens
on all interfaces, those lines were readable by anyone who could reach it.

Fix: log statements print a constant instead of the address.

```java
log.info("Sending expense receipt to payer {} - {}...", payer.userId(), LogPlaceholders.EMAIL);
```

```text
Sending expense receipt to payer 435375f4-9cef-41f2-bd23-1ba8c86ad957 - [email]...
```

- `LogPlaceholders.EMAIL` (`"[email]"`) lives in module `shared:utils`, package
  `pl.kaitoudev.tabkeeper.utils.logging`, which User and Notification services depend on.
- 15 places changed: nine log statements in the Notification listeners, four in
  `EmailNotificationService` (three log statements and the delivery-failure exception message)
  and two in `UserService`.
- The address is still used to send the mail; only logging changed.
- User IDs are still logged, so a line can be tied to a person through the database.

**New log statements must not print email addresses**; use the constant.

Considered and not used: a Logback pattern that masks anything resembling an address
(`a***@***k`). It works without touching the code, but it hides the problem instead of removing
it.

### Secrets

The logs of all five services were searched after a full Bruno run for JWTs, BCrypt password
hashes, `password` values and machine secrets. None were found. The only lines mentioning
"password" were SQL column names.

### Still logged

- Display names (for example in the `UserCreated` line) and user, group and expense IDs.
- At `DEBUG` level, which the central configuration enables for the application's own loggers,
  Group and Expense services log whole gRPC requests and responses, which contain IDs and
  amounts but no credentials.
- The exception `EmailAlreadyTakenException` still has the address in its message. That message
  is returned to the caller who supplied the address, and it did not appear in the logs, but
  the case was not exercised during the audit.

## 9. Verification

Carried out on the running Compose deployment after the Bruno workflow:

| Check | Result |
|---|---|
| Services pushing metrics | All five appeared as separate `job` values |
| Dashboard | Loads with 10 panels; every query returns data |
| Histograms | `_bucket` series exist for REST, gRPC and RabbitMQ |
| Cache panel | Hit ratios agreed with the observed lookups |
| RabbitMQ panel | All five queues counted |
| Failure test | With Group Service stopped, "Services reporting" fell to 4; group creation returned 503; Prometheus recorded about 9 or 10 HTTP 503 responses on `/api/v1/groups` and the same number of gRPC `UNAVAILABLE` calls; after restarting it, the stat returned to 5 |
| Log audit | No email address, token, password hash or secret in any service's log after a full workflow; 32 `[email]` placeholders in the User and Notification logs at the time of the check |
| Mail delivery | Mailpit received all 10 emails of the workflow with the real recipients |

The metrics also exposed a real fault: during a restart test the gateway returned 502 and 503
for about a minute, because services reached the wrong peer after their IP addresses changed.
That is described, with its fix, in [discovery.md](discovery.md).

## 10. Operation

```sh
# Start or rebuild only the monitoring stack
docker compose up -d prometheus grafana

# Run a query without the UI
curl -G http://localhost:9095/api/v1/query --data-urlencode 'query=up'

# Erase all stored metrics
docker compose stop prometheus && docker volume rm tabkeeper_tabkeeper_prometheus_data
```

The volume name has the Compose project name as a prefix; `docker volume ls` shows it.

| Task | How |
|---|---|
| Change the push interval or destination | `management.otlp.metrics.export` in the central `application.yaml`, then restart the services |
| Change the dashboard | Edit `docker/grafana/dashboards/tabkeeper.json` |
| Add a service to monitoring | Nothing; it inherits the central settings and appears as a new `job` |
| Change the Grafana password | `GRAFANA_ADMIN_PASSWORD` in `.env`, then recreate the container |

Compose refuses to start Grafana without `GRAFANA_ADMIN_PASSWORD`.

## 11. Limitations and possible improvements

- No alerting: nothing notifies anyone of a failure.
- Only application metrics. Databases, the RabbitMQ broker, Eureka, Config Server and Jaeger are
  not monitored.
- Metrics are pushed once every 10 seconds with no buffering; samples are lost while Prometheus
  is down.
- Prometheus and Grafana use plain HTTP; Grafana has a single administrator account. Prometheus
  accepts pushes from anyone on the Compose network.
- History is kept for 15 days, on one node.
- Logs are not aggregated or searchable after a container is removed, and Dozzle is exposed on
  all interfaces without authentication.
- Per-second panels can miss the first occurrence of a rare event.
- Metrics, traces and logs are linked by the trace ID in the logs only; Grafana is not connected
  to Jaeger.
