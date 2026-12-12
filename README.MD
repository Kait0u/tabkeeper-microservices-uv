# Tabkeeper

Tabkeeper: an expense splitting application. A credit project for the Microservices class, at VIZJA University (2026/2027).

## General

This project consists of 4 microservices and a gateway. It assumes a hybrid approach, 
where some aspects of the communications, like on-demand data fetching, are synchronous, 
whereas others (e.g. notifications) are asynchronous and event-driven.

## Tech Stack

* Java 25
* Spring Boot 4
* Spring Cloud
* PostgreSQL
* RabbitMQ

The full report is in [`docs/report`](docs/report) (Polish, LaTeX).

## Build and run

Prerequisites: Java 25, a locally installed Gradle, Docker with Compose, and `openssl`.
Run all commands from the repository root.

1. Build the application: `gradle build -x test`
2. Copy [`.env.example`](.env.example) to `.env` (ignored by Git) and fill in every value.
   The file explains how to generate each secret and its SHA-256 hash.
3. Provision the RabbitMQ definitions: [RabbitMQ setup](docker/rabbitmq/README.md).
4. Generate the gateway certificates once per checkout: `docker/tls/generate-certs.sh`
   (see [HTTPS](docs/https.md)).
5. Start the system: `docker compose up --build`

## Addresses

| Element | Address |
|---|---|
| REST gateway (Swagger UI at `/swagger-ui.html`) | `https://localhost:8443` |
| Eureka | `http://localhost:8761` |
| Mailpit | `http://localhost:8025` |
| RabbitMQ management | `http://localhost:15672` |
| Jaeger | `http://localhost:16686` |
| Grafana (user `admin`) | `http://localhost:3000` |
| Prometheus | `http://localhost:9095` |
| Dozzle | `http://localhost:9999` |
| gRPC: User, Group, Expense | `localhost:9090`, `9091`, `9092` |

The gRPC ports are for demonstration and development only. Do not expose them to untrusted
networks.

## Documentation

- [Configuration](docs/configuration.md)
- [Authentication](docs/authentication.md): JWT flows, service tokens, access rules, secret setup
- [HTTPS](docs/https.md)
- [Service discovery](docs/discovery.md)
- [Caching](docs/caching.md)
- [Tracing](docs/tracing.md)
- [Monitoring and logging](docs/monitoring.md)
- [API versioning](docs/api-versioning.md)
