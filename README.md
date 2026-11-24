# Event-Driven Order & Inventory Microservices Platform

[![CI](https://github.com/srimannarayanavarmaracha/event-driven-order-platform/actions/workflows/ci.yml/badge.svg)](https://github.com/srimannarayanavarmaracha/event-driven-order-platform/actions/workflows/ci.yml)
![Java](https://img.shields.io/badge/Java-21-ED8B00?style=flat-square&logo=openjdk&logoColor=white)
![Spring Boot](https://img.shields.io/badge/Spring_Boot-4.2-6DB33F?style=flat-square&logo=springboot&logoColor=white)
![Apache Kafka](https://img.shields.io/badge/Apache_Kafka-KRaft-231F20?style=flat-square&logo=apachekafka&logoColor=white)
![License](https://img.shields.io/badge/License-MIT-blue?style=flat-square)

A multi-module **Java 21 + Spring Boot 4.2 + Spring Cloud Gateway + Apache Kafka + PostgreSQL + React** distributed systems platform implementing real production reliability patterns: **Idempotency Keys**, **Transactional Outbox**, **Optimistic Locking (`@Version`)**, **Kafka Dead-Letter Queues (DLQ)**, and **PostgreSQL Partial/Covering Index Optimization**.

## Architecture

```mermaid
flowchart LR
    UI[React Control Plane] --> GW[Spring Cloud API Gateway :8084]
    GW --> OS[Order Service :8082]
    GW --> IS[Inventory Service :8083]
    OS -->|ACID Tx: Order + Idempotency + Outbox| PG[(PostgreSQL)]
    OS -->|OutboxRelayScheduler| K[[Apache Kafka]]
    K -->|order.created| IS
    IS -->|Optimistic Locking @Version| PG
    IS -->|inventory.reserved / rejected / .dlq| K
    K --> OS
```

## Distributed Systems Patterns Implemented

1. **Idempotent Order Creation (`OrderCommandService`):** Clients pass `Idempotency-Key`. Duplicate retries with identical SHA-256 request hashes return the original order (`X-Idempotency-Replayed: true`), while reused keys with altered payloads fail fast with `409 Conflict`.
2. **Transactional Outbox Pattern (`OutboxEvent` + `OutboxRelayScheduler`):** Eliminates the dual-write problem by committing the business entity and event payload in the same local database transaction before relaying asynchronously to Kafka.
3. **Optimistic Locking Against Overselling (`InventoryReservationService`):** Uses JPA `@Version` with bounded retries (`MAX_RETRIES = 8`) so concurrent order bursts never oversell scarce stock.
4. **Kafka Retry + Dead-Letter Queue (`@RetryableTopic` + `@DltHandler`):** Failed consumer events retry 3 times before routing to `.dlq` for safe inspection.
5. **PostgreSQL Partial & Covering Indexes (`sql/query-optimization-benchmark.sql`):** Partial index `WHERE published = false` keeps the outbox relay index compact as historical rows grow.

## Quick Start (Docker Compose)

```bash
cp .env.example .env
docker compose up --build
```
- **React Control Plane:** `http://localhost:3002`
- **API Gateway:** `http://localhost:8084`

## API Quick Check

```bash
# Place an order with an Idempotency-Key via the API Gateway
curl -i -X POST http://localhost:8084/api/v1/orders \
  -H "Content-Type: application/json" \
  -H "Idempotency-Key: order-req-1001" \
  -d '{"customerEmail":"engineer@example.com","sku":"CLOUD-K8S-NODE","quantity":2,"unitPrice":199.00}'

# Inspect committed outbox events
curl -s http://localhost:8084/api/v1/outbox
```

## Running All Multi-Module Tests

```bash
cd backend && ./mvnw test
```

## License

Licensed under the [MIT License](LICENSE).
