import { useEffect, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { Elements, PaymentElement, useElements, useStripe } from '@stripe/react-stripe-js';
import { api, money } from '../api.js';
import { stripePromise } from '../stripe.js';
import { useCart } from '../cart.jsx';

const BLANK = { fullName: '', line1: '', line2: '', city: '', state: '', postalCode: '', country: 'US' };

function PayNewCard({ onDone }) {
  const stripe = useStripe(); const elements = useElements();
  const [err, setErr] = useState(''); const [busy, setBusy] = useState(false);
  const pay = async (e) => {
    e.preventDefault(); if (!stripe) return; setBusy(true); setErr('');
    const { error } = await stripe.confirmPayment({ elements, confirmParams: { return_url: `${window.location.origin}/orders?paid=1` }, redirect: 'if_required' });
    if (error) { setErr(error.message); setBusy(false); } else onDone();
  };
  return (
    <form onSubmit={pay}>
      <PaymentElement />
      {err && <p className="error">{err}</p>}
      <button className="btn wide" disabled={busy || !stripe}>{busy ? 'Processing…' : 'Pay now'}</button>
    </form>
  );
}

function PaySavedCard({ clientSecret, onDone }) {
  const stripe = useStripe(); const [err, setErr] = useState(''); const [busy, setBusy] = useState(false);
  const pay = async () => {
    setBusy(true); setErr('');
    const { error } = await stripe.confirmCardPayment(clientSecret);
    if (error) { setErr(error.message); setBusy(false); } else onDone();
  };
  return <><button className="btn wide" onClick={pay} disabled={busy || !stripe}>{busy ? 'Processing…' : 'Pay with saved card'}</button>{err && <p className="error">{err}</p>}</>;
}

export default function Checkout() {
  const nav = useNavigate();
  const { cart, refresh } = useCart();
  const [addr, setAddr] = useState(BLANK);
  const [saveAddress, setSaveAddress] = useState(true);
  const [rates, setRates] = useState(null);      // shipping options for the current address
  const [rateId, setRateId] = useState(null);
  const [quote, setQuote] = useState(null);      // subtotal + shipping + tax
  const [methods, setMethods] = useState([]);
  const [method, setMethod] = useState('new');
  const [saveCard, setSaveCard] = useState(false);
  const [intent, setIntent] = useState(null);
  const [err, setErr] = useState(''); const [busy, setBusy] = useState(false);

  useEffect(() => {
    api('/api/me/address').then((a) => a && setAddr({ ...BLANK, ...a, line2: a.line2 || '' })).catch(() => {});
    api('/api/payments/methods').then((m) => { setMethods(m); if (m.length) setMethod(String(m[0].id)); }).catch(() => {});
  }, []);

  const chosen = rates?.find((r) => r.rateId === rateId);

  // price the order (shipping + sales tax) whenever the shipping choice changes
  useEffect(() => {
    if (!chosen) { setQuote(null); return; }
    let live = true;
    api('/api/orders/quote', { method: 'POST', body: { address: addr, shipmentId: chosen.shipmentId, rateId: chosen.rateId } })
      .then((q) => live && (setQuote(q), setErr('')))
      .catch((e) => live && setErr(e.message));
    return () => { live = false; };
  }, [rateId]); // eslint-disable-line react-hooks/exhaustive-deps

  const set = (k) => (e) => {
    setAddr({ ...addr, [k]: k === 'state' ? e.target.value.toUpperCase() : e.target.value });
    setRates(null); setRateId(null); setQuote(null);   // a new address needs new rates
  };

  const getRates = async (e) => {
    e.preventDefault(); setBusy(true); setErr('');
    try {
      const r = await api('/api/shipping/rates', { method: 'POST', body: { address: addr } });
      setRates(r); setRateId(r[0].rateId);
    } catch (x) { setErr(x.message); } finally { setBusy(false); }
  };

  const done = async () => { await refresh(); nav('/orders?paid=1'); };

  const start = async () => {
    setBusy(true); setErr('');
    try {
      const res = await api('/api/orders/checkout', { method: 'POST', body: {
        address: addr, saveAddress, saveCard: method === 'new' && saveCard,
        savedPaymentMethodId: method === 'new' ? null : Number(method),
        shipmentId: chosen.shipmentId, rateId: chosen.rateId } });
      setIntent(res);
    } catch (x) { setErr(x.message); } finally { setBusy(false); }
  };

  if (!intent && cart.lines.length === 0) return <div className="panel narrow"><h2>Nothing to check out</h2></div>;

  return (
    <div className="split">
      <section className="panel">
        {!intent ? (
          <>
            <form onSubmit={getRates}>
              <h2>Shipping address</h2>
              <p className="muted small">We ship within the United States.</p>
              <label>Full name<input required value={addr.fullName} onChange={set('fullName')} autoComplete="name" /></label>
              <label>Address<input required value={addr.line1} onChange={set('line1')} autoComplete="address-line1" /></label>
              <label>Apartment, suite (optional)<input value={addr.line2} onChange={set('line2')} autoComplete="address-line2" /></label>
              <div className="row">
                <label>City<input required value={addr.city} onChange={set('city')} autoComplete="address-level2" /></label>
                <label>State<input required maxLength={2} pattern="[A-Za-z]{2}" title="2-letter state code" value={addr.state} onChange={set('state')} autoComplete="address-level1" /></label>
                <label>ZIP<input required value={addr.postalCode} onChange={set('postalCode')} autoComplete="postal-code" /></label>
              </div>
              <label className="check"><input type="checkbox" checked={saveAddress} onChange={(e) => setSaveAddress(e.target.checked)} /> Save this address (stored encrypted)</label>
              <button className="btn wide" disabled={busy}>{busy && !rates ? 'Finding shipping options…' : rates ? 'Update shipping options' : 'See shipping options'}</button>
            </form>

            {rates && (
              <div className="stack" style={{ marginTop: '1.25rem' }}>
                <h2>Shipping method</h2>
                {rates.map((r) => (
                  <label key={r.rateId} className="check">
                    <input type="radio" name="rate" checked={rateId === r.rateId} onChange={() => setRateId(r.rateId)} />
                    <span className="grow">{r.carrier} {r.service}{r.estimatedDays ? <span className="muted small"> · about {r.estimatedDays} day{r.estimatedDays > 1 ? 's' : ''}</span> : null}</span>
                    <strong>{money(r.amount)}</strong>
                  </label>
                ))}

                <h2>Payment</h2>
                {methods.map((m) => (
                  <label key={m.id} className="check"><input type="radio" name="pm" checked={method === String(m.id)} onChange={() => setMethod(String(m.id))} /> {m.brand} ending {m.last4}</label>
                ))}
                <label className="check"><input type="radio" name="pm" checked={method === 'new'} onChange={() => setMethod('new')} /> Use a new card</label>
                {method === 'new' && <label className="check indent"><input type="checkbox" checked={saveCard} onChange={(e) => setSaveCard(e.target.checked)} /> Save this card for next time</label>}
                <button className="btn wide" disabled={busy || !quote} onClick={start}>{busy ? 'Reserving your items…' : 'Continue to payment'}</button>
              </div>
            )}
            {err && <p className="error">{err}</p>}
          </>
        ) : (
          <>
            <h2>Pay {money(intent.total)}</h2>
            <p className="muted small">Your items are held for 30 minutes.</p>
            {intent.usesSavedMethod ? (
              <Elements stripe={stripePromise}><PaySavedCard clientSecret={intent.clientSecret} onDone={done} /></Elements>
            ) : (
              <Elements stripe={stripePromise} options={{ clientSecret: intent.clientSecret }}><PayNewCard onDone={done} /></Elements>
            )}
          </>
        )}
      </section>
      <aside className="panel">
        <h2>Order summary</h2>
        <ul className="plain">{cart.lines.map((l) => <li key={l.id}><span>{l.quantity} × {l.description}</span><span>{money(l.lineTotal)}</span></li>)}</ul>
        <dl className="totals">
          <dt>Subtotal</dt><dd>{money(cart.subtotal)}</dd>
          <dt>Shipping</dt><dd>{quote ? money(quote.shipping) : <span className="muted small">Choose a method</span>}</dd>
          <dt>Sales tax</dt><dd>{quote ? money(quote.tax) : <span className="muted small">Calculated next</span>}</dd>
          <dt>Total</dt><dd><strong>{quote ? money(quote.total) : '—'}</strong></dd>
        </dl>
      </aside>
    </div>
  );
}
