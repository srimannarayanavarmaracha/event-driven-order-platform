# Event-Driven Order & Inventory Microservices Platform

[![CI](https://github.com/srimannarayanavarmaracha/event-driven-order-platform/actions/workflows/ci.yml/badge.svg)](https://github.com/srimannarayanavarmaracha/event-driven-order-platform/actions/workflows/ci.yml)
![Java](https://img.shields.io/badge/Java-21-ED8B00?style=flat-square&logo=openjdk&logoColor=white)
![Spring Boot](https://img.shields.io/badge/Spring_Boot-4.2-6DB33F?style=flat-square&logo=springboot&logoColor=white)
![Apache Kafka](https://img.shields.io/badge/Apache_Kafka-KRaft-231F20?style=flat-square&logo=apachekafka&logoColor=white)
![License](https://img.shields.io/badge/License-MIT-blue?style=flat-square)

A Java 21, Spring Boot, Spring Cloud Gateway, Apache Kafka, PostgreSQL, and React reference platform demonstrating idempotent commands, a transactional outbox, optimistic inventory locking, and retry/dead-letter handling.

> **Scope:** This is a portfolio-grade local development reference, not a production-certified commerce system. Compose uses a single Kafka broker, a single in-memory gateway operator, and plaintext Kafka inside an isolated Docker network. Production deployments require identity-provider integration, TLS/SASL, managed secrets, schema migrations, observability, multi-broker Kafka, and operational runbooks.

## Architecture

```mermaid
flowchart LR
    UI[React Control Plane] -->|HTTP Basic| GW[Spring Cloud API Gateway]
    GW --> OS[Order Service]
    GW --> IS[Inventory Read API]
    OS -->|Order + Idempotency + Outbox transaction| PG[(PostgreSQL)]
    OS -->|Outbox relay| K[[Kafka]]
    K -->|order.created| ISVC[Inventory Consumer]
    ISVC -->|Optimistic Locking @Version| PG
    ISVC -->|reserved / rejected| K
    K --> OS
```

## Reliability Patterns

- **Idempotent order creation:** clients send an `Idempotency-Key`; matching retries replay the original order, while a changed payload returns `409 Conflict`. Keys are limited to 128 safe ASCII characters.
- **Transactional outbox:** the order, idempotency record, and event payload are committed in one database transaction before asynchronous Kafka delivery.
- **At-least-once event delivery:** an outbox record is marked published only after Kafka acknowledges the send. A crash after Kafka acknowledgement but before the database commit can cause redelivery; consumers must therefore be idempotent. Run one relay instance in this demo.
- **Optimistic inventory locking:** JPA `@Version` protects concurrent stock updates with a bounded retry budget.
- **Kafka retries and DLQ:** failed order-event processing is retried and then routed to a dead-letter topic. DLQ logs do not print event payloads.

## Security Model

- All browser/API traffic passes through the API gateway and requires HTTP Basic authentication with a dedicated operator account.
- Browser state-changing requests require a token issued through an authenticated same-origin endpoint; the token is stored in a SameSite=Strict, JavaScript-readable CSRF cookie and echoed in `X-XSRF-TOKEN`. Credentials and tokens remain in page memory; no session cookie is used.
- The configured password is BCrypt-encoded in memory. Provide a unique password of at least 16 characters through `GATEWAY_ADMIN_PASSWORD`; never commit `.env`.
- Order and inventory service ports are not published to the host. PostgreSQL is bound to loopback for local administration; Kafka is not host-published.
- PostgreSQL bootstrap credentials are separate from the application login created on first database initialization.
- The outbox API returns operational metadata only and omits event payloads.
- The frontend container runs unprivileged and adds browser security headers.
- Kafka uses PLAINTEXT only on the isolated Compose data network. Do not expose this broker or reuse this configuration in production.

## Quick Start

1. Copy `.env.example` to `.env`.
2. Replace all placeholder passwords with different, long random values. Keep `.env` private.
3. Start the stack:

```bash
docker compose up --build
```

- React Control Plane: `http://localhost:3002`
- API Gateway: `http://localhost:8084`
- PostgreSQL (loopback only): `localhost:5434`

Sign in to the control plane using the gateway operator username and password from `.env`. Credentials remain in the page's memory and are not written to local storage.

### Existing PostgreSQL volumes

The application-role initialization script runs only when PostgreSQL creates a new data directory. If you already have a `postgres_data` volume, create the application role and grant database/schema permissions manually using the configured values before starting the services. Do not remove the volume with `docker compose down -v` unless you intentionally want to delete all persisted database data.

## API Example

```bash
curl -i -u "$GATEWAY_ADMIN_USERNAME:$GATEWAY_ADMIN_PASSWORD" \
  -X POST http://localhost:8084/api/v1/orders \
  -H "Content-Type: application/json" \
  -H "Idempotency-Key: order-request-1001" \
  -d '{"customerEmail":"buyer@example.com","sku":"CLOUD-K8S-NODE","quantity":2,"unitPrice":199.00}'
```

## Build and Test

```bash
cd backend
./mvnw clean verify
cd ../frontend
npm ci
npm audit --omit=dev
npm run build
```

## Operational Notes

- `ddl-auto: update` is retained for this self-contained demo. Use versioned Flyway/Liquibase migrations and `ddl-auto: validate` for production.
- The outbox relay intentionally demonstrates at-least-once delivery; it is not a multi-instance claim/lease implementation.
- The demo operator account is a single shared principal, not end-user identity or customer-level authorization.
- Configure TLS, Kafka SASL/ACLs, secret management, distributed tracing, metrics, backups, rate limits, and a production identity provider before deployment beyond local development.

## License

MIT. See [LICENSE](LICENSE).
