# Tabkeeper Authentication and Authorization

## 1. Design and trust model

User Service hosts two separate gRPC services:

- `tabkeeper.users.v1.UserService`: registration, self profile, exact-email invitee lookup.
- `tabkeeper.auth.v1.AuthService`: user login/refresh/logout and machine authentication.

User Service issues HS256-signed JWTs. Gateway, User, Group, and Expense services verify
them locally using the same secret, issuer, and audience. Notification Service only needs
its own machine credential, not the JWT signing secret.

JWT signing is not encryption: the payload is readable. Passwords and secrets are never
claims. There is no global user-role system. Ownership/membership remain relationships
owned by Group Service.

HS256 limitation: every holder of the signing secret can forge user or machine
identities. The design assumes equally trusted verifier applications. Allowlists do not
isolate a compromised verifier. Rate limiting and immediate token revocation are not
implemented by this work. The gateway's public API is served over HTTPS (see
[https.md](https.md)). Traffic between services is not encrypted.

## 2. User login and credentials

1. Register through `POST /api/v1/users` / `UserService.CreateUser`.
2. `UserService` uses `AuthService.createCredential` and BCrypt `PasswordEncoder` to store
   a `UserCredential` password hash. Registration does not issue tokens.
3. `POST /api/v1/auth/login` maps to `AuthService.Login(email, password)`.
4. `AuthService` resolves the exact email case-insensitively, checks BCrypt, and requires
   an active account. Unknown accounts still perform a BCrypt comparison against
   `unknownUserPasswordHash` to reduce timing differences.
5. A new independent `RefreshSession` is persisted and two credentials are returned.

| Credential | Format | Persistent storage | Purpose |
|---|---|---|---|
| Access token | HS256 JWT | Not stored | Identify the caller on protected requests |
| Refresh token | 32 random bytes, URL-safe Base64 without padding | SHA-256 digest only | Renew that login session |

JWT claims are `sub`, `iss`, `aud`, `iat`, `exp`, `jti`, and `principal_type`.
User tokens have a UUID subject and `principal_type=user`. Memberships and owner flags
are absent. Current relationships are checked at request time.

Login/refresh responses contain `accessToken`, `tokenType=Bearer`, `accessExpiresAt`,
`refreshToken`, and `refreshExpiresAt`. Expiries are ISO-8601 timestamps.

### Refresh

`POST /api/v1/auth/refresh` accepts `{"refreshToken":"..."}` without an access JWT.
User Service hashes the credential, locates its family, locks the session row, checks
expiry/revocation/account state, consumes the old token, and issues replacement tokens.

The original absolute session expiry never moves. Access expiry is capped at session
expiry. Consumed digests are retained: reusing one revokes its entire session, including
the latest refresh token. That revocation commits even though the request fails.
Signing/persistence failures instead roll back rotation.

Clients must serialize refreshes and store the replacement token. Retrying an old token
after a lost response triggers replay revocation and requires logging in again.

### Logout

`POST /api/v1/auth/logout` accepts a refresh credential and returns HTTP 204.
It revokes only that session. Unknown/repeated credentials are idempotent no-ops at
the Auth RPC layer. REST bodies still require a nonblank credential.

Previously issued access JWTs remain valid until expiry, including the verifier's
timestamp tolerance. Disabling an account prevents login/refresh but does not instantly
revoke its existing JWTs. Other login sessions are independent.

## 3. User request flow

```mermaid
sequenceDiagram
    participant Client
    participant Gateway
    participant Service as Receiving business service
    participant Group as Group Service
    Client->>Gateway: HTTP + Authorization: Bearer user JWT
    Note over Gateway: Spring Security verifies JWT locally
    Note over Gateway: JwtAuthenticationToken in SecurityContextHolder
    Gateway->>Service: RPC + per-call bearer metadata
    Note over Service: JwtServerInterceptor verifies JWT again
    Note over Service: GrpcAuthenticationContext holds verified identity
    alt Expense operation needs group membership
        Service->>Group: GetGroup + Expense Service JWT
        Group-->>Service: Group snapshot
        Note over Service: Check original human against snapshot
    end
    Note over Service: Enforce actor/resource rules before operation
    Service-->>Gateway: Result or gRPC error
    Gateway-->>Client: HTTP result or mapped error
```

Spring Security filters authenticate HTTP before controllers. `GrpcTokenRelay` reads the
verified `JwtAuthenticationToken`, does not copy a raw HTTP header, and creates a
new stub with `BearerTokenCallCredentials`. Shared stubs/channels retain no caller token.

The HTTP context is thread-bound and cleared by Spring Security after the request.
The relay runs synchronously. Moving it to an executor needs explicit context propagation.
Incoming gRPC uses `io.grpc.Context`, not Spring's HTTP thread-local context.
`Contexts.interceptCall` attaches the verified JWT to service callbacks. The RPC layer
extracts the actor and passes explicit user IDs into authorization helpers.

## 4. User access rules

| Operation | Enforced rule |
|---|---|
| Create group | Requested owner must match the verified human |
| List a user's groups | Requested user must be the verified human |
| Read group/members/check membership | Caller must belong to that group |
| Invite someone | Caller must be owner, and requested inviter must match caller |
| Read/accept invitation | Caller must be the recorded invitee, even before joining |
| Create expense | Caller must be payer and group member. Existing participant validation remains |
| Record repayment | Caller must be reporter and group member. Existing validation requires reporter to be repayer or recipient |
| Read expenses/repayments/balances | Caller must belong to the owning/requested group |
| Read full user profile | Self only, except the Notification machine grant |
| Exact-email lookup | Authenticated human. Only ID and display name returned |

The invitee lookup is `GET /api/v1/users/lookup?email=...` and `UserService.FindUserByEmail`.
The lookup is exact and case-insensitive. It is not a user-listing endpoint.
Financial histories filtered for another member remain visible to callers in the same group.

Authorization is enforced at service RPC entry points, not only in the gateway.
Expense-by-ID reads resolve the owning group before returning data. Financial algorithms
remain in `ExpenseService`. Some requests currently perform an additional group snapshot
for authorization. Membership decisions are not cached.

Invitation lifecycle behavior was not redesigned. This work checks the accepting user
but does not add a new repeated-acceptance policy.

## 5. Machine authentication and allowlists

Each internal caller has a separate random machine secret. User Service stores only its
SHA-256 digest in configuration. `AuthenticateService(client_id, client_secret)` verifies
that pair and derives the signed subject from the matched registry entry.

Machine tokens have `principal_type=service`, and their subject is `expense-service` or
`notification-service`. There are no user accounts, refresh tokens, or database sessions
for these identities. There is no public gateway endpoint for machine authentication.

```mermaid
sequenceDiagram
    participant Worker as Expense / Notification
    participant Auth as User Service Auth API
    participant Target as User / Group Service
    Note over Worker: ServiceTokenClient cache absent or near expiry
    Worker->>Auth: AuthenticateService(machine ID, secret)
    Note over Auth: Verify configured digest; derive identity
    Auth-->>Worker: Short-lived service JWT + expiry
    Note over Worker: Cache token in memory
    Worker->>Target: Lookup RPC + per-call service JWT
    Note over Target: Verify JWT; check method/subject allowlist
    Target-->>Worker: Lookup data or PERMISSION_DENIED
```

`ServiceTokenClient` discovers User Service through Eureka, opens a short-lived issuer
channel for renewal, and closes it afterward. Business calls still use their existing
discovery-managed channels. Token acquisition has a three-second deadline and is lazy:
application startup does not require the issuer to be reachable.

Renewal is synchronized and attempted before expiry.
Each successful initial acquisition or renewal logs the client ID and token expiry at
INFO level, never the token or secret. Reusing a cached token produces no renewal log.

Discovery/issuer availability failures may fall back to a cached token only while it
is still valid. Rejected machine
credentials fail, and no expired token is reused. Business operations are never retried by
this mechanism. Refresh margin should be smaller than service-token lifetime.

### Receiver-owned grants

| Receiver | Protected RPC | Permitted machine subjects |
|---|---|---|
| User Service | `UserService.GetUser` | `notification-service` |
| Group Service | `GroupService.GetGroup` | `expense-service`, `notification-service` |
| Expense Service | Any financial RPC | None |

All other protected machine calls are denied by default. Grants are exact full method
names obtained from generated descriptors, not service-wide wildcards.
Machine lookups may cross user/group boundaries, but only through those granted RPCs.
They currently reuse full `GetUser`/`GetGroup` responses rather than reduced-data RPCs.

Expense Service's machine grant does not authorize the human requesting an expense:
`ExpenseAuthorizationService` checks that human separately.
Notification processing uses machine identity and never requires a user JWT in RabbitMQ
events, so expired user sessions do not prevent recipient lookup.

## 6. Public endpoints and errors

HTTP anonymous POSTs: registration, login, refresh, logout.
HTTP anonymous GETs: root, Swagger/OpenAPI, and basic Actuator health/group paths.
Other HTTP requests need a bearer JWT. Health details/components are hidden.
Security is stateless: no form login, HTTP Basic, saved requests, session authentication,
or framework logout. CSRF is disabled because credentials use bearer headers, not cookies.
Token responses use `Cache-Control: no-store`. Auth DTOs/results redact `toString()`.

Omit Authorization headers from registration/login/refresh/logout. An invalid bearer
header can still be rejected by the HTTP filter even on an otherwise public endpoint.

gRPC registration and all Auth RPCs are public at the JWT layer. Each Auth operation
checks its own password, refresh credential, or machine secret. Health and reflection
remain public by exact method allowlist. Protected RPCs reject missing/invalid JWTs,
missing subjects, and missing/unknown principal types.

| Failure | gRPC | Gateway |
|---|---|---|
| Missing/invalid caller credentials | `UNAUTHENTICATED` | 401 |
| Actor mismatch, resource denial, ungranted machine method | `PERMISSION_DENIED` | 403 |
| Missing resource | `NOT_FOUND` | 404 |
| Internal machine authentication unavailable | `UNAVAILABLE` | 503 |
| Upstream deadline | `DEADLINE_EXCEEDED` | 504 |

Service `GlobalGrpcExceptionHandler` classes map domain failures, and gateway
`GrpcExceptionHandler` maps RPC status to ProblemDetail. Spring Security filter-level
401/403 responses occur before controllers and use framework bearer handling instead.
No token or credential is included in authentication failure messages.

## 7. Class responsibility index

Paths below are relative to each module's Java package root.

### `shared:security` - `pl.kaitoudev.tabkeeper.shared.security`

| Class | Responsibility |
|---|---|
| `JwtProperties` | Issuer, audience, shared secret, startup validation and redaction |
| `JwtKeyConfig` | HS256 key construction, explicit import, not auto-configuration |
| `JwtVerificationConfig` | Decoder pinned to HS256, issuer/audience/expiry validation and default 60-second skew |
| `JwtPrincipalClaims` | User/service principal claim constants |
| `ServiceIdentities` | Receiver-known machine subject constants |
| `SecretDigests` | SHA-256 hashing and constant-time digest comparison for random credentials |
| `grpc.BearerTokenCallCredentials` | Per-call outgoing bearer metadata |
| `grpc.JwtServerInterceptor` | Incoming verification, principal-type check, machine allowlist enforcement |
| `grpc.GrpcAuthenticationContext` | Current verified JWT, human ID extraction, actor equality checks |
| `grpc.GrpcServiceAccessPolicy` | Immutable deny-by-default method/subject grants |
| `grpc.GrpcPublicMethods` | Exact public health/reflection method names |
| `client.ServiceClientProperties` | Machine ID/secret and renewal margin |
| `client.ServiceTokenClientConfig` | Explicit opt-in bean wiring for machine token acquisition |
| `client.ServiceTokenClient` | Discovery-backed issuance, synchronized in-memory cache, per-call credentials |
| `exception.ForbiddenOperationException` | Domain permission denial |
| `exception.UnauthenticatedCallerException` | Missing/invalid required caller identity |
| `exception.ServiceAuthenticationException` | Internal machine-auth dependency failure |

### User Service - `pl.kaitoudev.tabkeeper.service.user`

| Class | Responsibility |
|---|---|
| `grpc.UserGrpcService` | Registration, self-profile authorization, minimal invitee lookup |
| `grpc.AuthGrpcService` | Separate Auth RPC request/response mapping |
| `domain.service.UserService` | Account persistence, BCrypt credential creation through AuthService, lookup |
| `domain.service.AuthService` | Human login, JWT/refresh issuance, refresh rotation/replay handling, logout |
| `domain.service.ServiceAuthService` | Machine credential verification and machine JWT issuance |
| `security.SecurityConfig` | BCrypt PasswordEncoder and SecureRandom beans |
| `security.AuthTokenConfig` | JWT encoder, clock, shared-key import and issuance settings |
| `security.AuthProperties` | Human access and absolute refresh-session lifetimes |
| `security.ServiceAuthProperties` | Machine token lifetime and configured credential digests |
| `grpc.config.GrpcAccessPolicyConfig` | Active interceptor, public Auth/registration RPCs, Notification lookup grant |
| `grpc.advice.GlobalGrpcExceptionHandler` | Safe gRPC authentication/authorization errors |
| `domain.entity.User`, `UserCredential` | Account status and BCrypt password persistence |
| `domain.entity.RefreshSession`, `RefreshToken` | Independent login families and consumed credential digests |
| `domain.repository.UserRepository` | Account/credential lookup including case-insensitive email |
| `domain.repository.UserCredentialRepository` | Existing credential repository. Login uses UserRepository's credential fetch |
| `domain.repository.RefreshSessionRepository` | Session persistence and pessimistic locking |
| `domain.repository.RefreshTokenRepository` | Digest lookup, family resolution, replay history |
| `domain.model.AuthTokens`, `ServiceAccessToken` | Redacted issuance results |
| `domain.exception.InvalidCredentialsException` | Generic human login rejection |
| `domain.exception.InvalidRefreshTokenException` | Generic refresh rejection |
| `domain.exception.InvalidServiceCredentialsException` | Generic machine login rejection |

`security.SecurityService` is a pre-existing password-encoding helper, not used by the
new token flow. `UserServiceGrpc` and `AuthServiceGrpc` are generated contract classes,
not the application service classes with similar names.

### Gateway - `pl.kaitoudev.tabkeeper.gateway`

| Class | Responsibility |
|---|---|
| `config.security.SecurityConfig` | Stateless HTTP filter chain and public path/method rules |
| `config.security.JwtConfig` | Imports shared JWT verification |
| `controller.AuthController` | Thin REST login/refresh/logout mapping and cache headers |
| `client.AuthGrpcClient` | Auth RPC calls over the existing User Service channel |
| `client.security.GrpcTokenRelay` | Captures verified HTTP JWT for outgoing protected RPCs |
| `client.UserGrpcClient`, `GroupGrpcClient`, `ExpenseGrpcClient` | Data mapping and protected per-call token forwarding. Registration remains anonymous |
| `config.grpc.UserGrpcClientConfig`, `GroupGrpcClientConfig`, `ExpenseGrpcClientConfig` | Existing discovery-backed channel/stub holders |
| `controller.UserController` | Registration/profile/lookup HTTP mapping |
| `domain.auth.AuthTokenDetails` | Redacted internal token response |
| `domain.user.UserLookupDetails` | Minimal invitee identity independent of HTTP DTOs |
| `dto.auth.LoginRequest`, `RefreshTokenRequest`, `LogoutRequest`, `AuthTokenResponse` | Validated/redacted REST credential payloads |
| `dto.user.FindUserResponse` | Minimal invitee response |
| `config.grpc.GrpcExceptionHandler` | Upstream gRPC-to-HTTP status mapping |

### Group Service - `pl.kaitoudev.tabkeeper.service.group`

- `grpc.config.GrpcAccessPolicyConfig`: active verifier/interceptor and machine grants.
- `grpc.GroupGrpcService`: extracts verified identity and enforces actor/invitee checks.
- `domain.service.GroupAuthorizationService`: explicit user-ID membership/ownership checks.
- `domain.service.GroupService`: authoritative membership/ownership queries and group operations.
- `domain.service.GroupInvitationService`: invitation persistence/acceptance, called only after RPC authorization.
- `grpc.advice.GlobalGrpcExceptionHandler`: permission/identity error mapping.

### Expense Service - `pl.kaitoudev.tabkeeper.service.expense`

- `grpc.config.GrpcAuthenticationConfig`: active incoming verifier, no machine financial grants,
  and outgoing machine-token client import.
- `grpc.ExpenseGrpcService`: verified actor equality and authorization before financial responses/operations.
- `domain.service.ExpenseAuthorizationService`: checks the human against a live group snapshot.
- `client.GroupGrpcClient`: authenticates snapshot requests as Expense Service.
- `domain.service.ExpenseService`: existing financial validation/calculations/persistence, without JWT parsing.
- `grpc.advice.GlobalGrpcExceptionHandler`: permission/identity/internal dependency error mapping.

### Notification Service - `pl.kaitoudev.tabkeeper.service.notification`

- `config.ServiceAuthenticationConfig`: imports the shared machine-token client.
- `client.UserGrpcClient`, `GroupGrpcClient`: authenticated background lookups using the
  notification identity. Existing directory interfaces and mail processing remain unchanged.

Existing `GrpcStubHolder`, `ChannelAndStub`, `UnavailableManagedChannelFactory`, and
`GrpcMappingUtils` in `shared:grpc-utils` retain channel availability and protobuf mapping
responsibilities. They store no per-user authentication state.

## 8. Configuration and provisioning

| Variable | Consumers | Default / purpose |
|---|---|---|
| `AUTH_JWT_SECRET` | Gateway, User, Group, Expense | Required. Random literal UTF-8 text, at least 32 bytes, not Base64-decoded |
| `AUTH_ISSUER` | Same verifiers and issuer | `tabkeeper-user-service` |
| `AUTH_AUDIENCE` | Same verifiers and issuer | `tabkeeper` |
| `AUTH_ACCESS_TOKEN_LIFETIME` | User | `15m` |
| `AUTH_REFRESH_TOKEN_LIFETIME` | User | `7d`, absolute |
| `AUTH_SERVICE_TOKEN_LIFETIME` | User | `5m` |
| `EXPENSE_SERVICE_AUTH_SECRET` | Expense | Required by Compose. Independent random machine secret |
| `EXPENSE_SERVICE_AUTH_SECRET_HASH` | User | Required by Compose. SHA-256 hex of the above exact text |
| `NOTIFICATION_SERVICE_AUTH_SECRET` | Notification | Required by Compose. A different random secret |
| `NOTIFICATION_SERVICE_AUTH_SECRET_HASH` | User | Required by Compose. SHA-256 hex of the above exact text |
| `AUTH_SERVICE_RENEWAL_MARGIN` | Expense, Notification | `30s`. Configure smaller than service-token lifetime |

Generate machine credentials locally without printing plaintext:

```sh
export EXPENSE_SERVICE_AUTH_SECRET="$(openssl rand -hex 32)"
export NOTIFICATION_SERVICE_AUTH_SECRET="$(openssl rand -hex 32)"
export EXPENSE_SERVICE_AUTH_SECRET_HASH="$(printf '%s' "$EXPENSE_SERVICE_AUTH_SECRET" | sha256sum | cut -d ' ' -f1)"
export NOTIFICATION_SERVICE_AUTH_SECRET_HASH="$(printf '%s' "$NOTIFICATION_SERVICE_AUTH_SECRET" | sha256sum | cut -d ' ' -f1)"
```

Persist values securely in the ignored root `.env` or external secret configuration.
Keep the existing `AUTH_JWT_SECRET`. Generate it once with `openssl rand -hex 32` if not
already configured. Hash the exact secret text with no trailing newline. Never commit
secrets or include them in logs, examples, request collections, or images.

Compose passes each variable only to its consumers. Direct IDE launches need the same
process-local environment, and Spring does not automatically read the root `.env`.
Configuration changes currently require restarts. Blank issuer-side machine digests
disable those logins. Blank client secrets permit isolated context startup but fail
closed when internal credentials are requested. Compose requires nonempty deployment values.

Build before creating images, because Dockerfiles copy prebuilt application JARs:

```sh
gradle build -x test
docker compose up --build
```

## 9. Verification and limits

The existing automated suite covers context startup, user token lifecycle and financial
behavior. Financial tests use mocked Group Service/notification dependencies, not full
security flows. Test profiles supply fixed nondeployment JWT secrets and disable live
discovery/broker listeners where applicable. No new test cases were added for this change.

The full containerized auth/permission flow still needs a recorded manual demonstration:

1. Register/login Alice, Bob, and an unrelated user. Missing/invalid JWT requests return 401.
2. Alice creates a group using her own owner ID. Spoofing another owner returns 403.
3. Bob cannot read the group yet, and only Alice can create an invitation.
4. Only Bob can view/accept his invitation. Afterward Bob can read group data.
5. Alice/Bob can create their own paid expenses. The unrelated user and payer spoofing fail.
6. Only a repayment party can report it, with reporter ID matching the token.
7. Exercise group snapshots and notification contact lookups with configured machine credentials.
8. A machine token for an ungranted RPC returns PERMISSION_DENIED. Direct protected gRPC
   calls without credentials return UNAUTHENTICATED.
9. Refresh replaces the token; replay revokes that refresh family, and logout blocks further refresh.

Do not treat passing domain tests as proof of the complete permission matrix or email delivery.
Further work includes TLS between services, rate limiting, expired-session cleanup, stronger production
secret/key isolation if desired, and dedicated authorization tests.

The [Bruno collection](../bruno/Tabkeeper/README.md) now provides authenticated REST and
gRPC workflows with separate Alice/Bob sessions, explicit per-request identity, refresh
rotation, self-profile checks, and logout. Individual requests use captured IDs/tokens
instead of fixed database IDs. Machine authentication is available as an optional gRPC
request with locally supplied credentials. Collection static/script checks do not replace
running it against the current containers.
