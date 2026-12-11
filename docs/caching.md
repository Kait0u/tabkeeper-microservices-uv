# Caching

## 1. Purpose

Notification Service looks up users and groups over gRPC to build each email. The same few
users and the same group come up repeatedly, for example during one session of invitations,
expenses and repayments. A short-lived cache avoids asking again for data it has just received.

Caching is optional in the assignment (part of "Data Persistence and Caching").

## 2. What is cached

| Cache | Method | Key | Value |
|---|---|---|---|
| `user-contacts` | `UserGrpcClient.getUser` | user ID | ID, display name, email |
| `group-contacts` | `GroupGrpcClient.getGroup` | group ID | ID, group name |

Deliberately **not** cached:

- Expense Service's group lookup: it decides who is a member, so stale data could wrongly allow
  or refuse an operation.
- Balances, expenses and repayments: financial results must be current.

## 3. Technology choices

| Part | Choice |
|---|---|
| API | Spring Cache annotations (`spring-boot-starter-cache`) |
| Store | Caffeine, in memory inside Notification Service |

The assignment suggests Redis or Caffeine. Caffeine needs no additional container, and with a
single Notification instance there is nothing to share between processes.

## 4. How it works

```text
RabbitMQ event
      ▼
Listener ──▶ NotificationContactResolver ──▶ cache proxy ──hit──▶ stored value
                                                  │
                                                 miss
                                                  ▼
                                   UserGrpcClient / GroupGrpcClient ──gRPC──▶ service
```

`@EnableCaching` makes Spring wrap the two client beans in a proxy.

- **Hit:** the method does not run, so there is no gRPC call and no machine-token request.
- **Miss:** the method runs and its result is stored.
- **Failure:** an exception stores nothing, so the next event tries again.

The proxy only applies to calls from another bean. A call from inside the same client class
would bypass the cache.

## 5. Implementation

All of it is in Notification Service.

| Item | Location |
|---|---|
| Cache names | `config/cache/CacheNames.java` |
| Enabling annotation | `config/cache/CacheConfig.java` |
| Cached methods | `@Cacheable` in `client/UserGrpcClient.java` and `client/GroupGrpcClient.java` |

```java
@Override
@Cacheable(CacheNames.USER_CONTACTS)
public UserContactDetails getUser(UUID userId) {
```

Spring Boot creates the cache manager from configuration, so no `CacheManager` bean is declared.

## 6. Configuration

In `infra/config-server/config/tabkeeper-notification-service.yaml`
(see [configuration.md](configuration.md)):

```yaml
spring:
  cache:
    type: caffeine
    cache-names: user-contacts,group-contacts
    caffeine:
      spec: maximumSize=500,expireAfterWrite=60s,recordStats
```

| Setting | Meaning |
|---|---|
| `cache-names` | Must match `CacheNames`; any other cache name is an error |
| `maximumSize=500` | Upper limit of entries in each cache |
| `expireAfterWrite=60s` | An entry is dropped 60 seconds after being stored |
| `recordStats` | Counts hits and misses |

A change applies after `docker compose restart notification-service`.

Tests do not read Config Server, so these limits do not apply to them.

## 7. Freshness

Entries are removed only by expiry or the size limit; changes in User or Group Service do not
evict them. An email may therefore use a name or address up to 60 seconds old.

Expiry is counted from when the entry was **written**. The assignment's example expires after
last **access**, which would keep a frequently read entry indefinitely.

## 8. Verification

Observed in Jaeger (see [tracing.md](tracing.md)) by counting Notification Service's lookup
calls during the Bruno workflow:

| Event, in order | Without cache | With cache |
|---|---|---|
| Invitation created | 2 | 2 |
| Invitation accepted | 2 | 0 |
| Expense created | 3 | 1 |
| Repayment created | 3 | 0 |
| **Total** | **10** | **3** |

The figures without the cache come from an earlier run of the same workflow.

To reproduce: run the workflow, open the `notification-service` traces in Jaeger, and compare an
invitation-created trace, which contains lookup spans, with a repayment-created one, which has
none.

Not verified: expiry after 60 seconds. There is no automated cache test.

## 9. Limitations and possible improvements

- The cache is local to one instance and is emptied by a restart. Several instances would each
  keep their own copy.
- No event-based invalidation.
- Hit and miss statistics are shown only as a hit ratio on the Grafana dashboard (see
  [monitoring.md](monitoring.md)), which counts from the last restart.
