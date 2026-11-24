-- PostgreSQL Index Optimization Script for Outbox Polling & Customer Order History
-- Run EXPLAIN (ANALYZE, BUFFERS) before and after index creation to compare Seq Scan vs Index Scan.

-- 1. Partial composite index for Outbox Relay polling (only unpublished rows are indexed)
CREATE INDEX CONCURRENTLY IF NOT EXISTS idx_outbox_unpublished_poll
    ON outbox_events (created_at ASC)
    WHERE published = false;

-- 2. Covering composite index for customer order history pagination
CREATE INDEX CONCURRENTLY IF NOT EXISTS idx_orders_customer_created_desc
    ON orders (customer_email, created_at DESC)
    INCLUDE (sku, quantity, total_amount, status);

-- Verification query for Outbox Relay:
EXPLAIN (ANALYZE, BUFFERS)
SELECT id, aggregate_id, topic, payload_json
FROM outbox_events
WHERE published = false
ORDER BY created_at ASC
LIMIT 50;
