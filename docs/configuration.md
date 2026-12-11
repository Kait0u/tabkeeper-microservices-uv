# Centralized configuration

Spring Cloud Config Server serves YAML files from this repository. Clients fetch them
**once, at startup**.

```text
infra/config-server/config/*.yaml
        │  read-only mount at /config
        ▼
config-server:8888
        │  internal network "confignet"
        ▼
gateway, user-service, group-service, expense-service, notification-service
```

Discovery and Config Server itself are not clients.

## Server

| Item | Value |
|---|---|
| Module | `infra/config-server` (`@EnableConfigServer`, Actuator) |
| Backend | `native` profile (local files, no Git), `file:/config` |
| Port | 8888, not published to the host |
| Health | `/actuator/health`, used by the Compose healthcheck |

## Files

All in `infra/config-server/config/`:

| File | Used by | Contents |
|---|---|---|
| `application.yaml` | all clients | Eureka URL, log levels, [tracing](tracing.md), [metrics export](monitoring.md) |
| `tabkeeper-gateway.yaml` | Gateway | Eureka registry, JWT verification, health visibility, gRPC discovery interval |
| `tabkeeper-user-service.yaml` | User | database/JPA/Flyway, gRPC port, RabbitMQ, Eureka instance, token issuance, machine secret hashes |
| `tabkeeper-group-service.yaml` | Group | database/JPA/Flyway, gRPC port, RabbitMQ, Eureka instance, JWT verification |
| `tabkeeper-expense-service.yaml` | Expense | as Group, plus machine client and gRPC discovery interval |
| `tabkeeper-notification-service.yaml` | Notification | RabbitMQ, mail, sender address, machine client, gRPC discovery interval, [lookup caches](caching.md) |

A file name must match the client's `spring.application.name`.

## Client

Each client has the `spring-cloud-starter-config` dependency, and its local `application.yaml`
holds only:

```yaml
spring:
  application:
    name: tabkeeper-group-service

---
spring:
  config:
    activate:
      on-profile: "!test"
    import: configserver:${CONFIG_SERVER_URL:http://config-server:8888}
```

The import is not `optional:`, so a client **fails to start** if Config Server is unreachable.

## Precedence

Highest first:

1. Command-line arguments and environment variables (for example `SPRING_DATASOURCE_URL`,
   `SPRING_MAIL_HOST` in Compose)
2. Central `<application-name>.yaml`
3. Central `application.yaml`
4. Local `application.yaml`

A central value overridden by an environment variable has no effect.

## Placeholders and secrets

`${...}` placeholders are served unchanged and resolved by the **client**, using its own
environment. Config Server therefore needs no secrets.

Never put secret values in the central files. They stay in the ignored `.env` and reach each
service through Compose.

## Network and access

- `confignet` is `internal: true` and contains only Config Server and the five clients.
- Config Server is attached to no other network.
- Clients also keep their other networks for normal traffic.
- There is **no authentication or TLS**; network isolation is the only protection.
  A production deployment would need both.

## Startup order

Clients use `depends_on: config-server: condition: service_healthy`. This applies to
`docker compose up`; before restarting a client alone, make sure Config Server is running.

## Changing configuration

| What changed | Command |
|---|---|
| A central YAML file | `docker compose restart <service>` |
| `.env` or `compose.yaml` environment | `docker compose up -d <service>` |
| Code or local `application.yaml` | `gradle bootJar`, then `docker compose up -d --build <service>` |

Config Server picks up edited files without a restart. Running clients keep their old values
until restarted; there is no live refresh. After editing the shared `application.yaml`,
restart every client that should receive the change.

To add a setting, put it in the service's file, or in `application.yaml` if all clients share it.

## Tests

Tests do not use Config Server:

- the `test` profile skips the import;
- `application-test.yaml` sets `spring.cloud.config.enabled: false`, without which startup
  fails for lack of an import;
- `application-test.yaml` defines the settings tests need.

Central changes do **not** reach tests, so update the test YAML when relevant.

## Running outside Compose

Config Server has no published port, so start a local one from the repository root:

```sh
gradle bootJar
java -jar infra/config-server/build/libs/config-server-0.0.1-SNAPSHOT.jar \
  --spring.cloud.config.server.native.search-locations=file:$PWD/infra/config-server/config/
```

Launch clients with `CONFIG_SERVER_URL=http://localhost:8888`, plus the environment variables
their central file references.

## Inspecting

```sh
# What Group Service receives
docker compose exec gateway wget -qO- http://config-server:8888/tabkeeper-group-service/default

# Who is on the network
docker network inspect tabkeeper_confignet

# Confirm a client fetched its configuration
docker compose logs group-service | grep "Located environment"
```

## Not included

Live refresh, Spring Cloud Bus, a Git backend, encryption, and secret storage.
