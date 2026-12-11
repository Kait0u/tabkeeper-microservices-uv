# HTTPS on the gateway

## 1. Purpose and scope

The gateway is the only part of the system reachable by outside clients. Without encryption,
anything sent to it, including passwords at login and the access and refresh tokens that follow,
travels as readable text and can be read or altered by anyone on the network path.

The gateway now serves **HTTPS only**, on port **8443**, using a certificate issued by a local
certificate authority created for this project.

In scope: the REST API of the gateway. **Not** in scope: traffic between the services (gRPC,
RabbitMQ, databases, Eureka, Config Server) and the monitoring tools; those remain plain HTTP or
TCP inside the Compose network (see section 10).

## 2. Concepts

| Term | Meaning |
|---|---|
| TLS | The protocol that encrypts a connection and lets the client check who it is talking to; HTTPS is HTTP over TLS |
| Certificate | A public document stating a server's name and public key, signed by an authority |
| Private key | The secret that proves the server owns its certificate; it must never be shared or committed |
| Certificate authority (CA) | An entity whose signature clients trust |
| Trust | A client accepts a certificate only if a CA it trusts signed it |
| SAN (subject alternative name) | The list of names a certificate is valid for; clients check this, not the older common name |
| PEM | The text file format for certificates and keys |
| Bundle | Spring Boot's name for a certificate and key used by a server |

Public websites use certificates signed by authorities that browsers already trust. For a local
project there is no public name to certify, so this project creates its own authority and each
client is told once to trust it.

## 3. Design

```text
docker/tls/generate-certs.sh ──creates──▶ docker/tls/certs/   (ignored by Git)
                                           ├─ ca.crt        public; given to clients
                                           ├─ ca.key        secret; never leaves the host
                                           ├─ gateway.crt   public
                                           └─ gateway.key   secret

client ──HTTPS :8443──▶ gateway container
                          /certs/gateway.crt  (mounted read-only)
                          /certs/gateway.key  (mounted read-only)
```

| Choice | Reason |
|---|---|
| Own CA, not a single self-signed certificate | Clients trust the CA once; the gateway certificate can be reissued without touching clients |
| HTTPS only, no plain HTTP port | Nothing can accidentally use an unencrypted connection |
| Port 8443 | The conventional alternative to 443, which needs elevated privileges |
| Only `gateway.crt` and `gateway.key` in the container | The CA key can sign certificates for any name; the gateway has no use for it |
| Unencrypted PEM key, outside Git | Simple, and adequate for a local project; the file is readable only by its owner |
| Configuration in Config Server | The central file holds only file paths, never key material |

## 4. Certificates

`docker/tls/generate-certs.sh` uses `openssl` and writes to `docker/tls/certs/`:

| Item | Detail |
|---|---|
| CA | RSA 4096-bit, subject `CN=Tabkeeper Local CA`, valid 365 days |
| Gateway certificate | RSA 2048-bit, subject `CN=localhost`, signed by the CA, valid 365 days |
| Names (SAN) | `DNS:localhost` and `IP:127.0.0.1` |
| Usage | server authentication only (`extendedKeyUsage=serverAuth`), not a CA (`basicConstraints=CA:FALSE`) |
| Permissions | both `.key` files are readable only by their owner |

The folder is listed in `.gitignore`. The script prints what it created. Running it again
**replaces all four files, including the CA**, so clients must then trust the new `ca.crt`. If it
is run to renew the gateway certificate, keep the same path and clients keep working.

## 5. Configuration

### Compose

```yaml
gateway:
  ports: [ "8443:8443" ]
  volumes:
    - ./docker/tls/certs/gateway.crt:/certs/gateway.crt:ro
    - ./docker/tls/certs/gateway.key:/certs/gateway.key:ro
```

- Only the two gateway files are mounted, individually.
- If a mounted file does not exist, Docker creates an empty directory with that name and
  startup fails. Run the script first.

### Config Server

`infra/config-server/config/tabkeeper-gateway.yaml`:

```yaml
server:
  port: 8443
  ssl:
    bundle: gateway

spring:
  ssl:
    bundle:
      pem:
        gateway:
          keystore:
            certificate: file:/certs/gateway.crt
            private-key: file:/certs/gateway.key
```

| Setting | Effect |
|---|---|
| `server.port` | The gateway listens on 8443 instead of 8080 |
| `server.ssl.bundle` | Serve HTTPS with the bundle named `gateway` |
| `spring.ssl.bundle.pem.gateway…` | Defines that bundle from the two PEM files |

The name `gateway` must match in both places. The embedded Tomcat server handles TLS; no Java code
is involved.

### Related changes

- The gateway's Dockerfile now states `EXPOSE 8443`.
- All URLs in the Bruno collection and the READMEs changed from `http://localhost:8080` to
  `https://localhost:8443`.
- Eureka lists the gateway on port 8443 (flagged there as a non-secure port, which is only a
  label). No service looks the gateway up.
- Tests are unaffected: they run on a random port without TLS.

## 6. Setting up

```sh
docker/tls/generate-certs.sh        # once per checkout
docker compose up -d gateway
```

### Trusting the CA

| Client | Steps |
|---|---|
| curl | `curl --cacert docker/tls/certs/ca.crt https://localhost:8443/…` |
| Bruno | Preferences → Certificates: enable SSL/TLS verification and set the custom CA certificate to the absolute path of `docker/tls/certs/ca.crt`. This is a per-user setting, not stored in the collection |
| Browser | Import `ca.crt` as a trusted authority; otherwise the browser shows a warning for the Swagger UI at `https://localhost:8443/swagger-ui.html` |

## 7. Operating

| Task | How |
|---|---|
| Inspect the served certificate | `echo \| openssl s_client -connect localhost:8443 -CAfile docker/tls/certs/ca.crt` |
| Check expiry | `openssl x509 -in docker/tls/certs/gateway.crt -noout -dates` |
| Renew or replace | Run the script, then `docker compose restart gateway` (the gateway reads the files at startup) |
| Use another host name | Add it to the `subjectAltName` line in the script, regenerate and restart |

Certificates last 365 days; the gateway fails TLS checks after that until they are renewed.

## 8. Verification

Checked on the running Compose deployment:

| Check | Result |
|---|---|
| Startup | `Tomcat started on port 8443 (https)`; settings fetched from Config Server |
| Files in the container | `gateway.crt` and `gateway.key` only; no CA key |
| Request with the CA | `200` through `localhost` and through `127.0.0.1` |
| Request without the CA | refused, certificate not trusted |
| Plain HTTP to 8443 | rejected with `400` |
| Old port 8080 | connection refused |
| Handshake | TLS 1.3, issued by `Tabkeeper Local CA`, verification OK |
| Protected endpoint without a token | still `401` |
| Bruno, with verification on and the CA set | two user registrations (`201`) and two logins (`200`) succeeded |

The same settings were first tried against the unmodified gateway JAR in a throwaway run before
being applied to the deployment. The remaining steps of the Bruno workflow were not repeated after
the change, since the transport is independent of the request.

## 9. Effect on other documents

Bruno requests and the READMEs use `https://localhost:8443`. Nothing else in the architecture
changes: the gateway still forwards the user's token to the services in the same way.

## 10. Limitations and possible improvements

- Only the public API is encrypted. gRPC between services, including the machine-token
  exchange and forwarded user tokens, RabbitMQ, the databases, Eureka, Config Server, Jaeger,
  Prometheus, Grafana and Dozzle use unencrypted connections.
- Internal and administrative ports (databases, RabbitMQ, gRPC ports, Eureka, Dozzle) are
  published on all host interfaces; binding them to `127.0.0.1` is a simple further step.
- Dozzle, Prometheus, Eureka and Config Server have no authentication.
- The authority is private: browsers and other clients trust it only after manual setup, and the
  certificate is valid only for `localhost` and `127.0.0.1`.
- The private keys are unencrypted files, and there is no automated renewal.
- No redirect from HTTP to HTTPS and no HSTS header; plain HTTP is simply not offered.
- HTTP/2 is not enabled.
- Mutual TLS between services would be the natural step after encrypting the internal calls.
