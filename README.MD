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

## Build and run

Prerequisites: Java 25, a locally installed Gradle, and Docker with Compose.
Run commands from the repository root.

```sh
gradle build -x test
```

Configure PostgreSQL and RabbitMQ credentials through the environment or an ignored
`.env` file: `USER_DB_PASSWORD`, `GROUP_DB_PASSWORD`, `EXPENSE_DB_PASSWORD`,
`RABBITMQ_PASSWORD`, and `RABBITMQ_APP_PASSWORD`. Provision the ignored broker definitions
as described in [RabbitMQ setup](docker/rabbitmq/README.md).

User Service now also requires the signing secret described below. Once configured:

```sh
docker compose up --build
```

The REST gateway is at `http://localhost:8080`, Eureka at `http://localhost:8761`,
Mailpit at `http://localhost:8025`, and RabbitMQ management at `http://localhost:15672`.
User, Group, and Expense gRPC endpoints are on localhost ports 9090, 9091, and 9092.

## User Service authentication — stage 1

User Service exposes two separate gRPC services on the same port:

- `tabkeeper.users.v1.UserService`: existing user operations.
- `tabkeeper.auth.v1.AuthService`: `Login`, `Refresh`, and `Logout`.

The auth contract is in
[`auth_service.proto`](contracts/user-contracts/src/main/proto/tabkeeper/auth/v1/auth_service.proto).
Gateway auth endpoints, downstream token verification, group authorization, service tokens,
and login throttling are not implemented in this stage. Existing business endpoints are
**not protected by this change**. TLS remains a separate planned addition; do not expose
plaintext credentials or bearer tokens over untrusted networks.

Gateway auth integration is in progress: the gateway imports the shared JWT verifier,
but auth endpoints, token forwarding, and explicit HTTP access rules are not implemented
yet. Spring's default resource-server security applies; this intermediate state is not the
completed auth integration.

The gateway's `AuthGrpcClient` can call login, refresh, and logout through the existing
discovery-managed User Service channel. Auth and User stubs share that channel; no separate
connection or discovery loop is introduced. Auth calls use a five-second deadline and
perform no application-level retries. REST auth endpoints remain the next step.

The gateway and User Service receive the same `AUTH_JWT_SECRET`, `AUTH_ISSUER`, and
`AUTH_AUDIENCE` through Compose. Direct/IDE launches must provide the secret to each
process separately. Token lifetimes remain User Service settings.

### Shared security library

`shared:security` contains the reusable JWT configuration:

- `JwtProperties`: issuer, audience, shared secret, and startup validation.
- `JwtKeyConfig`: constructs the HS256 key from literal secret text.
- `JwtVerificationConfig`: verifies HS256 signatures, issuer, audience, and timestamps,
  and requires an expiry claim. Timestamp checks use Spring Security's default
  60-second clock-skew tolerance.

Applications opt in through explicit configuration imports, not custom auto-configuration.
User Service imports key configuration for signing and keeps its token lifetimes,
issuance, refresh persistence, and logout logic local. The gateway imports verification
configuration; verification does not call Auth Service.
The library defines no HTTP access rules, gRPC interceptors, or group permissions yet.

### JWT configuration

Supply these settings externally; never commit the signing secret:

| Environment variable | Purpose / default |
|---|---|
| `AUTH_JWT_SECRET` | Required cryptographically random shared secret, at least 32 UTF-8 bytes; used literally, not Base64-decoded |
| `AUTH_ISSUER` | Default `tabkeeper-user-service` |
| `AUTH_AUDIENCE` | Default `tabkeeper` |
| `AUTH_ACCESS_TOKEN_LIFETIME` | Default `15m` |
| `AUTH_REFRESH_TOKEN_LIFETIME` | Default `7d`; absolute session lifetime |

Lifetimes must be positive whole seconds, with access lifetime shorter than refresh lifetime.
Access tokens issued near session expiry are capped at that expiry.
The application does not generate a secret on startup: preserve the same value across
restarts. The gateway and, when downstream verification is implemented, each service need this
same secret and must pin verification to HS256. Any holder of this secret can also issue
tokens; this is the deliberate tradeoff of shared-secret signing.

Generate a secret once, for example with OpenSSL:

```sh
openssl rand -hex 32
```

Store the generated value as `AUTH_JWT_SECRET` in the ignored root `.env` file for Compose,
or in the User Service process environment when launching directly.
The hexadecimal output above is used as literal text; no decoding or key files are needed.
Changing the secret makes previously issued access tokens unverifiable by consumers using
the new secret. Never put it in container images, logs, request collections, or tracked files.

### Auth RPC usage

1. Register through the existing `UserService.CreateUser` operation.
2. Call `AuthService.Login` with `email` and `password`. Email lookup is case-insensitive.
   The response contains an access JWT, an opaque refresh token, token type `Bearer`,
   and access/session expiry timestamps.
3. Before access expires, or after expiry, call `AuthService.Refresh` with the refresh token.
   Store both replacement tokens; the previous refresh token cannot be used again.
   This call does not require an unexpired access token.
4. Call `AuthService.Logout` with a refresh token to revoke that login session.
   Other login sessions are unaffected. Repeated/unknown-token logout is a no-op.

Access JWTs are HS256-signed, not encrypted. Their claims contain user ID, issuer,
audience, issued/expiry times, token ID, and `principal_type=user`; no passwords, email,
memberships, or global roles are embedded. Invalid credentials or refresh tokens produce
gRPC `UNAUTHENTICATED` without disclosing account existence/state.

Refresh tokens are random credentials; PostgreSQL stores only SHA-256 digests.
Rotation locks a session row, marks the old digest consumed, and inserts a successor.
Reuse revokes the entire session, including its newest refresh token. Clients must serialize
refresh attempts; retrying an already-consumed token after a lost response also triggers
revocation and requires a fresh login. Signing/persistence failures roll back rotation.
Consumed digests are retained for replay detection; automatic expired-session cleanup is
not yet implemented.

Logout and disabled-account refresh rejection do not immediately revoke existing access
JWTs: those remain cryptographically valid until expiry. Normal business endpoint
verification/authorization will be added in subsequent stages.
