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
  const [customerEmail, setCustomerEmail] = useState('');
  const [sku, setSku] = useState('CLOUD-K8S-NODE');
  const [quantity, setQuantity] = useState(1);
  const [idempotencyKey, setIdempotencyKey] = useState(() => `idem-${Date.now()}`);
  const [lastBanner, setLastBanner] = useState('');
  const [username, setUsername] = useState('');
  const [password, setPassword] = useState('');
  const [connected, setConnected] = useState(false);
  const [csrfToken, setCsrfToken] = useState('');
  const [authError, setAuthError] = useState('');
  const [loading, setLoading] = useState(false);

  const authorization = connected ? `Basic ${btoa(`${username}:${password}`)}` : '';

  async function apiFetch(path: string, init: RequestInit = {}) {
    const headers = new Headers(init.headers);
    headers.set('Authorization', authorization);
    const method = (init.method || 'GET').toUpperCase();
    if (!['GET', 'HEAD', 'OPTIONS', 'TRACE'].includes(method) && csrfToken) {
      headers.set('X-XSRF-TOKEN', csrfToken);
    }
    return fetch(`${API_BASE}${path}`, { ...init, headers });
  }

  async function refresh() {
    const [inventoryResponse, ordersResponse, outboxResponse] = await Promise.all([
      apiFetch('/api/v1/inventory'),
      apiFetch('/api/v1/orders'),
      apiFetch('/api/v1/outbox')
    ]);
    if ([inventoryResponse, ordersResponse, outboxResponse].some((response) => response.status === 401)) {
      setConnected(false);
      setCsrfToken('');
      setAuthError('Authentication failed. Check the gateway operator credentials.');
      throw new Error('Authentication required');
    }
    if (![inventoryResponse, ordersResponse, outboxResponse].every((response) => response.ok)) {
      throw new Error('One or more API requests failed.');
    }
    setInventory(await inventoryResponse.json());
    setOrders(await ordersResponse.json());
    setOutbox(await outboxResponse.json());
  }

  useEffect(() => {
    if (connected) {
      setLoading(true);
      refresh()
        .then(() => setAuthError(''))
        .catch((error: unknown) => setAuthError(error instanceof Error ? error.message : 'Unable to load platform data.'))
        .finally(() => setLoading(false));
    }
    // Credentials are intentionally kept only in component memory.
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [connected]);

  async function connect(e: React.FormEvent) {
    e.preventDefault();
    setAuthError('');
    try {
      const response = await fetch(`${API_BASE}/api/csrf`, {
        headers: { Authorization: `Basic ${btoa(`${username}:${password}`)}` }
      });
      if (!response.ok) {
        throw new Error(response.status === 401
          ? 'Authentication failed. Check the gateway operator credentials.'
          : `Unable to initialize secure session (HTTP ${response.status}).`);
      }
      const payload = await response.json() as { token?: string };
      if (!payload.token) {
        throw new Error('The gateway did not issue a CSRF token.');
      }
      setCsrfToken(payload.token);
      setConnected(true);
    } catch (error) {
      setConnected(false);
      setCsrfToken('');
      setAuthError(error instanceof Error ? error.message : 'Unable to connect securely.');
    }
  }

  function disconnect() {
    setConnected(false);
    setCsrfToken('');
    setUsername('');
    setPassword('');
    setInventory([]);
    setOrders([]);
    setOutbox([]);
    setAuthError('');
  }

  async function submitOrder(e: React.FormEvent) {
    e.preventDefault();
    const selected = inventory.find((item) => item.sku === sku);
    const unitPrice = selected ? selected.unitPrice : 199.0;
    try {
      const response = await apiFetch('/api/v1/orders', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json', 'Idempotency-Key': idempotencyKey },
        body: JSON.stringify({ customerEmail, sku, quantity, unitPrice })
      });
      if (response.status === 401) {
        disconnect();
        throw new Error('Your gateway session is no longer authorized.');
      }
      if (!response.ok) {
        const detail = await response.text();
        throw new Error(`Order request failed (HTTP ${response.status}). ${detail}`);
      }
      const replayed = response.headers.get('X-Idempotency-Replayed') === 'true';
      setLastBanner(replayed
        ? `Idempotency replay detected (key: ${idempotencyKey}); no duplicate order created.`
        : `Order created and outbox event committed atomically (key: ${idempotencyKey}).`);
      await refresh();
    } catch (error) {
      setLastBanner(error instanceof Error ? error.message : 'Order request failed.');
    }
  }

  return (
    <div className="container">
      <div style={{ marginBottom: 20 }}>
        <h1 style={{ margin: 0 }}>Event-Driven Order &amp; Outbox Platform</h1>
        <p style={{ margin: '4px 0 0', color: '#475569' }}>
          Spring Cloud Gateway + Order Service + Kafka + Inventory Optimistic Locking
        </p>
      </div>

      <section className="card" style={{ marginBottom: 16 }}>
        <h2 style={{ marginTop: 0 }}>Gateway Operator Authentication</h2>
        {!connected ? (
          <form onSubmit={connect}>
            <label htmlFor="operator-username">Username</label>
            <input id="operator-username" className="input" autoComplete="username" value={username}
              onChange={(event) => setUsername(event.target.value)} required />
            <label htmlFor="operator-password">Password</label>
            <input id="operator-password" className="input" type="password" autoComplete="current-password"
              value={password} onChange={(event) => setPassword(event.target.value)} required />
            <button className="btn" type="submit">Connect securely</button>
          </form>
        ) : (
          <div>
            <p>Authenticated as <strong>{username}</strong>. Credentials are held in page memory only.</p>
            <button className="btn" type="button" onClick={disconnect}>Disconnect</button>
          </div>
        )}
        {authError && <p role="alert">{authError}</p>}
        {loading && <p aria-live="polite">Loading platform data…</p>}
      </section>

      {lastBanner && (
        <div className="card" role="status" style={{ marginBottom: 16, background: '#eff6ff', borderColor: '#bfdbfe' }}>
          {lastBanner}
        </div>
      )}

      {connected && <>
        <div className="grid">
          <div className="card">
            <h2 style={{ marginTop: 0 }}>Place Idempotent Order</h2>
            <form onSubmit={submitOrder}>
              <label>Customer Email</label>
              <input className="input" type="email" maxLength={150} value={customerEmail}
                onChange={(event) => setCustomerEmail(event.target.value)} required />
              <label>SKU</label>
              <select className="input" value={sku} onChange={(event) => setSku(event.target.value)}>
                {inventory.map((item) => (
                  <option key={item.sku} value={item.sku}>
                    {item.sku} ({item.availableQty} available - ${item.unitPrice})
                  </option>
                ))}
              </select>
              <label>Quantity</label>
              <input className="input" type="number" min={1} max={10000} value={quantity}
                onChange={(event) => setQuantity(Number(event.target.value))} required />
              <label>Idempotency-Key (reuse to test deduplication)</label>
              <input className="input" maxLength={128} value={idempotencyKey}
                onChange={(event) => setIdempotencyKey(event.target.value)} required />
              <div style={{ display: 'flex', gap: 10 }}>
                <button className="btn" type="submit">Submit Order</button>
                <button className="btn" type="button" style={{ background: '#475569' }}
                  onClick={() => setIdempotencyKey(`idem-${Date.now()}`)}>New Key</button>
              </div>
            </form>
          </div>

          <div className="card">
            <h2 style={{ marginTop: 0 }}>Inventory Stock (@Version Optimistic Lock)</h2>
            <table>
              <thead><tr><th>SKU</th><th>Available</th><th>Reserved</th><th>Price</th></tr></thead>
              <tbody>{inventory.map((item) => (
                <tr key={item.sku}><td>{item.sku}</td><td>{item.availableQty}</td>
                  <td>{item.reservedQty}</td><td>${item.unitPrice}</td></tr>
              ))}</tbody>
            </table>
          </div>
        </div>

        <div className="grid" style={{ marginTop: 20 }}>
          <div className="card">
            <h2 style={{ marginTop: 0 }}>Orders ({orders.length})</h2>
            <table>
              <thead><tr><th>ID</th><th>SKU</th><th>Qty</th><th>Status</th></tr></thead>
              <tbody>{orders.map((order) => (
                <tr key={order.id}><td>#{order.id}</td><td>{order.sku}</td>
                  <td>{order.quantity}</td><td>{order.status}</td></tr>
              ))}</tbody>
            </table>
          </div>
          <div className="card">
            <h2 style={{ marginTop: 0 }}>Transactional Outbox ({outbox.length})</h2>
            <table>
              <thead><tr><th>Topic</th><th>Order</th><th>Published</th><th>Retries</th></tr></thead>
              <tbody>{outbox.map((event) => (
                <tr key={event.id}><td>{event.topic}</td><td>#{event.aggregateId}</td>
                  <td>{event.published ? 'Yes' : 'Pending'}</td><td>{event.retryCount}</td></tr>
              ))}</tbody>
            </table>
          </div>
        </div>
      </>}
    </div>
  );
}
