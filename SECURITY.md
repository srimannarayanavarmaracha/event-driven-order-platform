# Security Policy

## Supported Use

This repository is a portfolio/reference implementation intended for local development and code review. It is not production-certified and must not be deployed with the Compose development configuration on a public network.

## Reporting a Vulnerability

Use GitHub's private vulnerability reporting feature when available. Do not publish credentials, customer data, or exploit details in public issues.

## Current Security Boundaries

- Browser/API requests are authenticated at the gateway using one operator account.
- CSRF protection is enabled. The gateway issues a token from an authenticated same-origin endpoint, stores it in a SameSite=Strict cookie, and validates the matching `X-XSRF-TOKEN` header on unsafe methods.
- Order and inventory services are reachable only on private Compose networks; their ports are not published to the host.
- PostgreSQL application access uses a separate login from the bootstrap superuser.
- Kafka is plaintext and intended only for the isolated local Compose network.
- The demo has no customer identity model, per-customer authorization, production secrets manager, or multi-instance outbox leasing.

## Before Production Use

Integrate an OIDC/OAuth2 identity provider and enforce customer/tenant authorization; enable TLS and Kafka SASL/ACLs; use a managed secret store; migrate schema management to Flyway/Liquibase; add rate limiting, audit trails, backups, monitoring, and tested disaster-recovery procedures; and complete an independent security review.
