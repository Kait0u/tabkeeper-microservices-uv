# Service discovery

## 1. Purpose

The gateway, Expense and Notification call other services over gRPC. Instead of fixed addresses,
they ask a **service registry**, Netflix Eureka, where a service currently is.

| Term | Meaning |
|---|---|
| Registry | The Eureka server, holding the list of running instances |
| Registration | A service telling the registry its name, address and port |
| Heartbeat (lease renewal) | A periodic "I am still alive" message |
| Lease | How long a registration stays valid without a heartbeat |
| Registry fetch | A service downloading the list and keeping a local copy |
| Discovery | Looking a service up by name in that local copy |

## 2. Components

```text
                        ┌────────────────────────┐
        register +      │  discovery (Eureka)    │     register +
        heartbeat  ───▶ │  :8761                 │ ◀── heartbeat
        fetch registry  └────────────────────────┘     fetch registry

 gateway ──gRPC──▶ user-service-app:9090
         ──gRPC──▶ group-service-app:9091
         ──gRPC──▶ expense-service-app:9092

 expense-service      ──gRPC──▶ group
 notification-service ──gRPC──▶ user, group
```

Eureka only answers "where is it?". Calls go directly from caller to receiver, not through it.

## 3. The registry server

Module `infra/discovery`:

- dependency `spring-cloud-starter-netflix-eureka-server`;
- `TabkeeperDiscoveryApplication` annotated with `@EnableEurekaServer`;
- its own `application.yaml`: port 8761, `register-with-eureka: false`, `fetch-registry: false`,
  because it is a single server with no peers;
- it does not use Config Server;
- Compose publishes port 8761 and checks `/actuator/health`.

The dashboard is at `http://localhost:8761`.

## 4. Registration

All five application services register. Their names come from `spring.application.name`:

| Registered name | Registered address | gRPC port | Looked up by |
|---|---|---|---|
| `tabkeeper-user-service` | `user-service-app` | 9090 | gateway, notification, token client |
| `tabkeeper-group-service` | `group-service-app` | 9091 | gateway, expense, notification |
| `tabkeeper-expense-service` | `expense-service-app` | 9092 | gateway |
| `tabkeeper-gateway` | container hostname | none | nobody |
| `tabkeeper-notification-service` | container hostname | none | nobody |

### Settings

Shared, in `infra/config-server/config/application.yaml`:

```yaml
eureka:
  client:
    service-url:
      defaultZone: ${EUREKA_URL:http://localhost:8761/eureka/}
```

In the User, Group and Expense files (User shown):

```yaml
spring:
  grpc:
    server:
      port: 9090

eureka:
  instance:
    prefer-ip-address: false
    hostname: ${EUREKA_HOSTNAME:localhost}
    non-secure-port: ${spring.grpc.server.port}
    metadata-map:
      gRPC_port: ${spring.grpc.server.port}
```

| Setting | Effect |
|---|---|
| `prefer-ip-address: false` | Register a host name instead of an IP address |
| `hostname` | The name to register; Compose supplies it as `EUREKA_HOSTNAME` |
| `non-secure-port` | The instance's port in Eureka; set to the gRPC port, since these services serve no HTTP |
| `metadata-map.gRPC_port` | The value callers actually read to build a connection |

The registry entry also has an `ipAddr` field. Callers do not use it.

The gateway additionally sets `fetch-registry: true` and `registry-fetch-interval-seconds: 30`.

## 5. Networking

User, Group and Expense are on two Docker networks: `default` for application traffic and
`confignet` for Config Server. Each therefore has two IP addresses.

```yaml
user-service:
  networks:
    default:
      aliases: [ user-service-app ]
    confignet: {}
  environment:
    EUREKA_HOSTNAME: user-service-app
```

An alias is an extra DNS name that exists on one network only. `user-service-app` always resolves
to the service's address on `default`, so discovered traffic stays off `confignet`.

Each gRPC service listens on its own port. Compose publishes the same ports to the host
(`9090`, `9091`, `9092`) for direct testing with Bruno, which does not use discovery.

### Why a name and a distinct port

Originally the services registered IP addresses and all listened on port 9090. This caused a
fault, found through the Prometheus metrics:

1. With two networks, Eureka registered an address from either one, not consistently.
2. After a restart, Docker could give a service's old IP to a different service.
3. Callers using the old entry reached the wrong service, which answered `UNIMPLEMENTED`; the
   gateway returned 502. In the observed case this lasted about a minute.

Registering names alone was not sufficient: a caller kept the IP it had already resolved, and
because another gRPC service accepted connections on the same port, it never resolved the name
again. In testing it stayed misrouted for the whole two-minute observation.

| Measure | What it solves |
|---|---|
| Register a network alias | The registered address stays correct across restarts |
| Distinct port per service | A stale IP refuses the connection, which makes gRPC resolve the name again |

**A new gRPC service needs both:** its own alias and a port no other gRPC service uses.

## 6. How a caller uses discovery

There are six client configuration classes (`*GrpcClientConfig`), one per caller and target:

| Caller | Targets |
|---|---|
| Gateway | User, Group, Expense |
| Expense | Group |
| Notification | User, Group |

Each owns a `GrpcStubHolder` (module `shared:grpc-utils`), which keeps the current channel and
gRPC stub. Business code takes the stub from the holder for every call.

### At startup

The holder begins with a placeholder: an in-process channel with no server behind it. A call made
before a real address is known fails with `UNAVAILABLE`, which the gateway returns as HTTP 503.

### Every 5 seconds

A scheduled `synchronizeStub()` method runs (`tabkeeper.grpc.discovery-refresh-interval`,
default `PT5S`):

```text
ask DiscoveryClient for instances of the target
 ├─ none found                  → warn, keep the current channel
 ├─ first instance has no
 │  gRPC_port metadata          → log an error, switch to the placeholder
 ├─ host:port unchanged         → do nothing
 └─ host:port changed           → build a new channel, give it to the holder
```

Details:

- It always takes the **first** instance returned. There is no load balancing.
- Only instances with status `UP` are returned (the Eureka client default).
- Channels are plaintext and carry the tracing interceptor (see [tracing.md](tracing.md)).
- The holder swaps channel and stub atomically, then shuts the old channel down, allowing up to
  10 seconds for calls in progress. It also closes the channel when the application stops.

With names registered, `host:port` normally stays the same across restarts, so the channel is
kept. A changed IP behind the name is handled inside gRPC: the connection fails and gRPC resolves
the name again.

### Machine-token requests

`ServiceTokenClient` (module `shared:security`) does not use a holder. When a token needs
renewing, it looks up User Service, opens a short-lived channel from the same host and
`gRPC_port`, makes the call and closes it.

## 7. Timing

| Interval | Value | Source |
|---|---|---|
| Heartbeat | 30 s | Eureka default, shown in the registry |
| Lease expiry without heartbeat | 90 s | Eureka default, shown in the registry |
| Client registry fetch | 30 s | Default; set explicitly for the gateway |
| Channel synchronization | 5 s | Application setting |

Because of these caches, a change is not visible to callers immediately. After startup,
`No instance found` warnings are normal until the services have registered and the registry has
been fetched.

Stopped instances can remain listed as `DOWN` for a while; callers ignore them.

## 8. Failure behaviour

| Situation | Behaviour |
|---|---|
| Target not yet registered | Calls fail with `UNAVAILABLE` (503 at the gateway) |
| Target restarting | 503 until it is reachable again |
| Registry returns no instance | Caller keeps its last channel |
| Eureka unavailable | Callers continue with their local copy and existing channels; new changes are not learned |

Application services do not wait for Eureka in Compose; they register once it is reachable.
Eureka's self-preservation mode is left at its default.

## 9. Not resolved through Eureka

Config Server, RabbitMQ, the databases, Mailpit, Jaeger and Prometheus are reached by their fixed
Compose names.

## 10. Running outside Compose

`EUREKA_HOSTNAME` then defaults to `localhost`, which is correct only when all services run on the
same machine. The distinct ports allow that. Set `EUREKA_URL` if the registry is elsewhere.

## 11. Verification

- The registry listed the three gRPC services with their alias names and ports.
- Inside the gateway container each alias resolved to a `default` network address.
- All three services were stopped and started in a different order, twice with changed IP
  addresses, while the gateway kept running. Requests to User, Group and Expense, including
  Expense's own call to Group, returned only 503 while services restarted and then the expected
  responses, within about 45 seconds. No request reached the wrong service.

To inspect:

```sh
# Registered instances
curl -H 'Accept: application/json' http://localhost:8761/eureka/apps

# What the gateway resolves
docker compose exec gateway getent hosts user-service-app

# Channel changes
docker compose logs gateway | grep ManagedChannel
```

Notification's lookups were not part of the restart test; they use the same mechanism.

## 12. Limitations and possible improvements

- One registry instance: no redundancy.
- The dashboard and registry API have no authentication, and port 8761 is published on all
  host interfaces.
- No load balancing across replicas, and the fixed aliases and ports assume one instance of each
  service.
- gRPC traffic between services is not encrypted.
- Six nearly identical client configuration classes; sharing them is a recorded future direction.
