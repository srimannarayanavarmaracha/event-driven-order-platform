import { useEffect, useState } from 'react';

interface InventoryItem {
  id: number;
  sku: string;
  productName: string;
  availableQty: number;
  reservedQty: number;
  unitPrice: number;
}

interface Order {
  id: number;
  customerEmail: string;
  sku: string;
  quantity: number;
  totalAmount: number;
  status: string;
  statusReason: string | null;
}

interface OutboxEvent {
  id: string;
  aggregateId: string;
  topic: string;
  published: boolean;
  retryCount: number;
}

const API_BASE = import.meta.env.VITE_API_BASE || '';

export default function App() {
  const [inventory, setInventory] = useState<InventoryItem[]>([]);
  const [orders, setOrders] = useState<Order[]>([]);
  const [outbox, setOutbox] = useState<OutboxEvent[]>([]);
  const [customerEmail, setCustomerEmail] = useState('architect@bigtech.dev');
  const [sku, setSku] = useState('CLOUD-K8S-NODE');
  const [quantity, setQuantity] = useState(1);
  const [idempotencyKey, setIdempotencyKey] = useState(() => `idem-${Date.now()}`);
  const [lastBanner, setLastBanner] = useState('');

  async function refresh() {
    const [invRes, ordRes, outRes] = await Promise.all([
      fetch(`${API_BASE}/api/v1/inventory`),
      fetch(`${API_BASE}/api/v1/orders`),
      fetch(`${API_BASE}/api/v1/outbox`)
    ]);
    if (invRes.ok) setInventory(await invRes.json());
    if (ordRes.ok) setOrders(await ordRes.json());
    if (outRes.ok) setOutbox(await outRes.json());
  }

  useEffect(() => {
    refresh().catch(() => undefined);
  }, []);

  async function submitOrder(e: React.FormEvent) {
    e.preventDefault();
    const selected = inventory.find((i) => i.sku === sku);
    const unitPrice = selected ? selected.unitPrice : 199.0;
    const res = await fetch(`${API_BASE}/api/v1/orders`, {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        'Idempotency-Key': idempotencyKey
      },
      body: JSON.stringify({ customerEmail, sku, quantity, unitPrice })
    });
    const replayed = res.headers.get('X-Idempotency-Replayed') === 'true';
    setLastBanner(
      res.ok
        ? replayed
          ? `Idempotency Replay Detected (Key: ${idempotencyKey}) — No duplicate order created.`
          : `Order Created + Outbox Event Committed Atomically (Key: ${idempotencyKey}).`
        : `Order Request Returned HTTP ${res.status}`
    );
    await refresh();
  }

  return (
    <div className="container">
      <div style={{ marginBottom: 20 }}>
        <h1 style={{ margin: 0 }}>Event-Driven Order &amp; Outbox Platform</h1>
        <p style={{ margin: '4px 0 0', color: '#475569' }}>
          Spring Cloud Gateway + Order Service (Idempotency &amp; Outbox) + Kafka + Inventory Optimistic Locking
        </p>
      </div>

      {lastBanner && (
        <div className="card" style={{ marginBottom: 16, background: '#eff6ff', borderColor: '#bfdbfe' }}>
          {lastBanner}
        </div>
      )}

      <div className="grid">
        <div className="card">
          <h2 style={{ marginTop: 0 }}>Place Idempotent Order</h2>
          <form onSubmit={submitOrder}>
            <label>Customer Email</label>
            <input className="input" value={customerEmail} onChange={(e) => setCustomerEmail(e.target.value)} />
            <label>SKU</label>
            <select className="input" value={sku} onChange={(e) => setSku(e.target.value)}>
              {(inventory.length > 0 ? inventory : [{ sku: 'CLOUD-K8S-NODE', productName: 'Managed Kubernetes Node', availableQty: 25, reservedQty: 0, unitPrice: 199, id: 1 }]).map((item) => (
                <option key={item.sku} value={item.sku}>
                  {item.sku} ({item.availableQty} avail - ${item.unitPrice})
                </option>
              ))}
            </select>
            <label>Quantity</label>
            <input className="input" type="number" min={1} value={quantity} onChange={(e) => setQuantity(Number(e.target.value))} />
            <label>Idempotency-Key (keep same key to test deduplication)</label>
            <input className="input" value={idempotencyKey} onChange={(e) => setIdempotencyKey(e.target.value)} />
            <div style={{ display: 'flex', gap: 10 }}>
              <button className="btn" type="submit">Submit Order</button>
              <button
                className="btn"
                type="button"
                style={{ background: '#475569' }}
                onClick={() => setIdempotencyKey(`idem-${Date.now()}`)}
              >
                New Key
              </button>
            </div>
          </form>
        </div>

        <div className="card">
          <h2 style={{ marginTop: 0 }}>Inventory Stock (@Version Optimistic Lock)</h2>
          <table>
            <thead>
              <tr>
                <th>SKU</th>
                <th>Avail</th>
                <th>Reserved</th>
                <th>Price</th>
              </tr>
            </thead>
            <tbody>
              {inventory.map((i) => (
                <tr key={i.sku}>
                  <td>{i.sku}</td>
                  <td>{i.availableQty}</td>
                  <td>{i.reservedQty}</td>
                  <td>${i.unitPrice}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </div>

      <div className="grid" style={{ marginTop: 20 }}>
        <div className="card">
          <h2 style={{ marginTop: 0 }}>Orders ({orders.length})</h2>
          <table>
            <thead>
              <tr>
                <th>ID</th>
                <th>SKU</th>
                <th>Qty</th>
                <th>Status</th>
              </tr>
            </thead>
            <tbody>
              {orders.map((o) => (
                <tr key={o.id}>
                  <td>#{o.id}</td>
                  <td>{o.sku}</td>
                  <td>{o.quantity}</td>
                  <td>{o.status}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>

        <div className="card">
          <h2 style={{ marginTop: 0 }}>Transactional Outbox Events ({outbox.length})</h2>
          <table>
            <thead>
              <tr>
                <th>Topic</th>
                <th>Order</th>
                <th>Published</th>
                <th>Retries</th>
              </tr>
            </thead>
            <tbody>
              {outbox.map((e) => (
                <tr key={e.id}>
                  <td>{e.topic}</td>
                  <td>#{e.aggregateId}</td>
                  <td>{e.published ? 'Yes' : 'Pending'}</td>
                  <td>{e.retryCount}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </div>
    </div>
  );
}
