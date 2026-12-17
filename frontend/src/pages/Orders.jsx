import { useEffect, useState } from 'react';
import { useSearchParams } from 'react-router-dom';
import { api, money } from '../api.js';

const STATUS = {
  PENDING_PAYMENT: ['Waiting for payment', 'warn'],
  PROCESSING: ['Being fulfilled', 'info'],
  FULFILLED: ['Fulfilled', 'ok'],
  CANCELLED: ['Cancelled', 'bad'],
  REFUNDED: ['Refunded', 'warn'],
};

export default function Orders() {
  const [orders, setOrders] = useState(null);
  const [err, setErr] = useState('');
  const [notice, setNotice] = useState('');
  const justPaid = useSearchParams()[0].get('paid');

  useEffect(() => {
    const load = () => api('/api/orders').then(setOrders).catch((e) => setErr(e.message));
    load();
    if (justPaid) { const t = setTimeout(load, 3000); return () => clearTimeout(t); }  // webhook may land a moment after payment
  }, [justPaid]);

  const requestReturn = async (o) => {
    const reason = prompt(`Why would you like to return order #${o.id}? (Please read our returns policy first.)`);
    if (!reason || !reason.trim()) return;
    try { await api(`/api/orders/${o.id}/return-request`, { method: 'POST', body: { reason } }); setNotice(`Return request sent for order #${o.id}. We'll email you with next steps.`); }
    catch (e) { setErr(e.message); }
  };

  return (
    <div className="stack">
      <h2>Your orders</h2>
      {notice && <p className="notice">{notice}</p>}
      {justPaid && <p className="notice">Payment received. Your order will show as “Being fulfilled” in a few seconds.</p>}
      {err && <p className="error">{err}</p>}
      {orders?.length === 0 && <p className="muted">No orders yet.</p>}
      {orders?.map((o) => {
        const [label, tone] = STATUS[o.status];
        return (
          <article className="panel" key={o.id}>
            <header className="between"><strong>Order #{o.id}</strong><span className={`pill ${tone}`}>{label}</span></header>
            <p className="muted small">Placed {new Date(o.createdAt).toLocaleDateString()}{o.fulfilledAt && ` · Fulfilled ${new Date(o.fulfilledAt).toLocaleDateString()}`}</p>
            <ul className="plain">{o.items.map((i, n) => <li key={n}><span>{i.quantity} × {i.description}</span><span>{money(i.unitPrice * i.quantity)}</span></li>)}</ul>
            {o.trackingNumber && <p className="small">Shipped via {o.shippingCarrier}{o.shippingService ? ` ${o.shippingService}` : ''} · Tracking {o.trackingUrl ? <a href={o.trackingUrl} target="_blank" rel="noreferrer">{o.trackingNumber}</a> : o.trackingNumber}</p>}
            <dl className="totals"><dt>Shipping{o.shippingService && !o.trackingNumber ? ` (${o.shippingCarrier} ${o.shippingService})` : ''}</dt><dd>{money(o.shipping)}</dd><dt>Sales tax</dt><dd>{money(o.tax)}</dd><dt>Total</dt><dd><strong>{money(o.total)}</strong></dd>{Number(o.refundedAmount) > 0 && <><dt>Refunded</dt><dd>{money(o.refundedAmount)}</dd></>}</dl>
            {o.status === 'FULFILLED' && <button className="link small" onClick={() => requestReturn(o)}>Request a return</button>}
          </article>
        );
      })}
    </div>
  );
}
