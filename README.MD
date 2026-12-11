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
`RABBITMQ_PASSWORD`, `RABBITMQ_APP_PASSWORD`, and `GRAFANA_ADMIN_PASSWORD`. Provision the ignored broker definitions
as described in [RabbitMQ setup](docker/rabbitmq/README.md).

User Service now also requires the signing secret described below. The gateway serves HTTPS,
so create its certificates once per checkout (see [HTTPS](docs/https.md)):

```sh
docker/tls/generate-certs.sh
```

Once everything is configured:

```sh
docker compose up --build
```

The REST gateway is at `https://localhost:8443`, Eureka at `http://localhost:8761`,
Mailpit at `http://localhost:8025`, and RabbitMQ management at `http://localhost:15672`.
User, Group, and Expense gRPC endpoints are on localhost ports 9090, 9091, and 9092.
Services find each other through Eureka; see [service discovery](docs/discovery.md).
Jaeger traces are at `http://localhost:16686`; see [the tracing guide](docs/tracing.md).
The Grafana dashboard is at `http://localhost:3000` (user `admin`), Prometheus at
`http://localhost:9095`, and live logs in Dozzle at `http://localhost:9999`; see
[monitoring and logging](docs/monitoring.md).

## Configuration

The gateway and the four services fetch their settings from Config Server at startup.
The files are in `infra/config-server/config/`; restart a service to apply a change.
Launches outside Compose need a local Config Server and `CONFIG_SERVER_URL`.
See [the configuration guide](docs/configuration.md).

Notification Service briefly caches user and group lookups; see [caching](docs/caching.md).

## Authentication

See [the full authentication guide](docs/authentication.md) for all flows, class responsibilities,
access policies, machine credential setup, verification steps, and known limitations.

User Service exposes two separate gRPC services on the same port:

- `tabkeeper.users.v1.UserService`: existing user operations.
- `tabkeeper.auth.v1.AuthService`: `Login`, `Refresh`, `Logout`, and `AuthenticateService`.

The auth contract is in
[`auth_service.proto`](contracts/user-contracts/src/main/proto/tabkeeper/auth/v1/auth_service.proto).
JWT verification and user/group scoping are active at business-service RPC boundaries.
Internal callers use short-lived machine tokens and receiver-owned method allowlists.
The public API uses HTTPS ([details](docs/https.md)). Encryption between services and login
throttling remain separate work; do not expose internal ports to untrusted networks.

Gateway auth integration is in progress: the gateway imports the shared JWT verifier,
implements REST auth endpoints, applies explicit stateless HTTP access rules, and forwards
verified access tokens on protected business RPCs. Receiving services independently
authenticate calls and apply user/resource or machine-method permissions.

The gateway's `AuthGrpcClient` can call login, refresh, and logout through the existing
discovery-managed User Service channel. Auth and User stubs share that channel; no separate
connection or discovery loop is introduced. Auth calls use a five-second deadline and
perform no application-level retries.

Gateway, User, Group, and Expense services receive the same `AUTH_JWT_SECRET`, `AUTH_ISSUER`, and
`AUTH_AUDIENCE` through Compose. Direct/IDE launches must provide the secret to each
process separately. Token lifetimes remain User Service settings.

### Shared security library

`shared:security` contains the reusable JWT configuration:

- `JwtProperties`: issuer, audience, shared secret, and startup validation.
- `JwtKeyConfig`: constructs the HS256 key from literal secret text.
- `JwtVerificationConfig`: verifies HS256 signatures, issuer, audience, and timestamps,
  and requires an expiry claim. Timestamp checks use Spring Security's default
  60-second clock-skew tolerance.
- `BearerTokenCallCredentials`: attaches a captured token to an individual gRPC call
  using `authorization: Bearer <token>` metadata without modifying shared channel state.
- `JwtServerInterceptor`: reusable incoming-RPC authentication with an exact anonymous
  method allowlist. It rejects missing/invalid bearer credentials, missing subjects,
  and missing/unknown `principal_type` claims
  with gRPC `UNAUTHENTICATED`, without returning token validation details.
- `GrpcServiceAccessPolicy`: immutable, deny-by-default grants from exact RPC methods
  to service identities. A service token without a grant receives `PERMISSION_DENIED`.
- `GrpcAuthenticationContext`: exposes the verified JWT through gRPC's per-call context.
  `Contexts.interceptCall` scopes it to service callbacks; anonymous RPCs have no JWT context.

Applications opt in through explicit configuration imports, not custom auto-configuration.
User Service imports key configuration for signing and keeps its token lifetimes,
issuance, refresh persistence, and logout logic local. The gateway imports verification
configuration; verification does not call Auth Service.
The library defines no HTTP access rules or group permissions. User, Group, and Expense
services register the interceptor; their local authorization helpers enforce resource scope.
Expense and Notification use `ServiceTokenClient` for authenticated internal lookups.
The shared security module uses the BOM-managed SLF4J API with each service's existing
logging backend. Successful service-token acquisition/renewal logs the client ID and
expiry at INFO level, never credentials.

Discovery-managed gRPC stub holders close retired channels on replacement, including
unavailable placeholders, and close their current channel on application shutdown.
Cleanup allows up to ten seconds for active RPCs to finish before forcing closure.

### Internal service RPC grants

The receiving service owns its machine-access policy:

| Receiver | RPC | Permitted service subjects |
|---|---|---|
| User Service | `UserService.GetUser` | `notification-service` |
| Group Service | `GroupService.GetGroup` | `expense-service`, `notification-service` |

`GrpcAccessPolicyConfig` in each receiver defines these grants using generated gRPC
method descriptors. No other protected RPC has a machine grant. Public RPCs, once
explicitly configured as anonymous, remain public independently of this policy.

The interceptor distinguishes `principal_type=user` from `principal_type=service`.
Service subjects must be listed for the requested method; user tokens do not receive
machine privileges and must satisfy the owning service's user authorization.
The allowlist itself neither checks user membership nor grants resource-scoped user access.
The listed machine lookups are intended to work across resources without group membership;
Expense Service must still authorize the requesting user before financial operations.

These policies reuse the existing `GetUser`/`GetGroup` responses, not new reduced-data RPCs.
Service-token issuance/acquisition and interceptor registration are active. Under the chosen HS256 trust
model, holders of the shared signing secret can forge identities; the policy does not
provide isolation from a compromised verifier.

### JWT configuration

Supply these settings externally; never commit the signing secret:

| Environment variable | Purpose / default |
|---|---|
| `AUTH_JWT_SECRET` | Required cryptographically random shared secret, at least 32 UTF-8 bytes; used literally, not Base64-decoded |
| `AUTH_ISSUER` | Default `tabkeeper-user-service` |
| `AUTH_AUDIENCE` | Default `tabkeeper` |
| `AUTH_ACCESS_TOKEN_LIFETIME` | Default `15m` |
| `AUTH_REFRESH_TOKEN_LIFETIME` | Default `7d`; absolute session lifetime |
| `AUTH_SERVICE_TOKEN_LIFETIME` | User Service; default `5m` |
| `EXPENSE_SERVICE_AUTH_SECRET` | Expense Service's independent machine credential |
| `EXPENSE_SERVICE_AUTH_SECRET_HASH` | Its SHA-256 hex digest, supplied only to User Service |
| `NOTIFICATION_SERVICE_AUTH_SECRET` | Notification Service's independent machine credential |
| `NOTIFICATION_SERVICE_AUTH_SECRET_HASH` | Its SHA-256 hex digest, supplied only to User Service |
| `AUTH_SERVICE_RENEWAL_MARGIN` | Expense/Notification; default `30s` |

Compose now requires both machine secrets and their matching digests. Follow the
[provisioning commands](docs/authentication.md#8-configuration-and-provisioning) before startup.

Lifetimes must be positive whole seconds, with access lifetime shorter than refresh lifetime.
Access tokens issued near session expiry are capped at that expiry.
The application does not generate a secret on startup: preserve the same value across
restarts. The gateway and each verifying business service need this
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

### Gateway REST auth endpoints

The thin REST controller maps requests to Auth RPCs and returns their results:

| Endpoint | JSON request | Success |
|---|---|---|
| `POST /api/v1/auth/login` | `email`, `password` | `200` with tokens |
| `POST /api/v1/auth/refresh` | `refreshToken` | `200` with replacement tokens |
| `POST /api/v1/auth/logout` | `refreshToken` | `204`, no body |

Login/refresh responses contain `accessToken`, `tokenType`, `accessExpiresAt`,
`refreshToken`, and `refreshExpiresAt`. Expiry values are ISO-8601 timestamps.
Responses use `Cache-Control: no-store`; request/response DTOs redact credentials
from `toString()`. Invalid bodies produce HTTP `400`; Auth Service authentication
failures map through the existing gateway gRPC advice to HTTP `401`.
Password verification, token issuance, rotation, and revocation remain entirely in
User Service.

### Gateway HTTP access rules

- Anonymous POST access: `/api/v1/users` (registration), `/api/v1/auth/login`,
  `/api/v1/auth/refresh`, and `/api/v1/auth/logout`.
- Anonymous GET access: `/`, Swagger UI, OpenAPI documents, and `/actuator/health`
  including health-group paths. Health details and component information are hidden.
- Every other request requires a valid access JWT in `Authorization: Bearer <token>`.
- No HTTP Basic authentication, form login, security sessions, saved requests, or
  framework `/logout` endpoint are used. CSRF is disabled for this bearer-header API.
  Internal error dispatches are allowed so application errors retain their HTTP status.

Registration/login/refresh/logout requests should omit the `Authorization` header.
Their anonymous access does not bypass validation of an invalid bearer token if one
is nevertheless supplied. Refresh/logout authenticate through the refresh token in
their JSON body, not an access JWT.

Spring Security handles missing/invalid access tokens before controller invocation,
returning HTTP `401` with a bearer challenge rather than a login-page redirect.
Filter-level access denials use HTTP `403`; these framework responses do not use the
controller advice's ProblemDetail body. Auth RPC failures reaching the controller still
use the existing gRPC-to-HTTP advice.

Gateway authentication establishes identity. Receiving services enforce membership/ownership,
actor equality, invitee-only acceptance, and method-scoped machine grants.

### Gateway-to-gRPC token forwarding

The gateway's `GrpcTokenRelay` reads the verified `JwtAuthenticationToken` from Spring
Security's request-thread context. It creates a new stub copy with per-call
`BearerTokenCallCredentials`; the shared stub and channel retain no caller token.
Spring Security clears its thread-bound context after request processing.
The relay runs synchronously on the request thread; moving client calls to background
executors would require explicit security-context propagation.

User profile reads and all Group/Expense RPCs forward the caller's access JWT.
User registration and Auth login/refresh/logout RPCs do not depend on access tokens.
Protected client calls without verified JWT authentication are rejected rather than
forwarded anonymously. No raw incoming Authorization header is trusted or copied.

This forwards identity; receiving services independently verify it and enforce permissions.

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
JWTs: those remain cryptographically valid until expiry, including the verifier's clock-skew tolerance.
