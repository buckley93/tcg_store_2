import { useEffect, useState } from 'react';
import { Elements, PaymentElement, useElements, useStripe } from '@stripe/react-stripe-js';
import { api } from '../api.js';
import { stripePromise } from '../stripe.js';
import { useAuth } from '../auth.jsx';

const BLANK = { fullName: '', line1: '', line2: '', city: '', state: '', postalCode: '', country: 'US' };

function AddCard({ onSaved }) {
  const stripe = useStripe(); const elements = useElements();
  const [err, setErr] = useState(''); const [busy, setBusy] = useState(false);
  const save = async (e) => {
    e.preventDefault(); setBusy(true); setErr('');
    const { error } = await stripe.confirmSetup({ elements, confirmParams: { return_url: window.location.href }, redirect: 'if_required' });
    if (error) { setErr(error.message); setBusy(false); return; }
    await api('/api/payments/methods/sync', { method: 'POST' });
    onSaved();
  };
  return <form onSubmit={save}><PaymentElement />{err && <p className="error">{err}</p>}<button className="btn" disabled={busy || !stripe}>{busy ? 'Saving…' : 'Save card'}</button></form>;
}

export default function Account() {
  const { user, logout } = useAuth();
  const [addr, setAddr] = useState(BLANK);
  const [msg, setMsg] = useState('');
  const [methods, setMethods] = useState([]);
  const [secret, setSecret] = useState(null);

  const loadMethods = () => api('/api/payments/methods').then(setMethods);
  useEffect(() => {
    api('/api/me/address').then((a) => a && setAddr({ ...BLANK, ...a, line2: a.line2 || '' }));
    loadMethods();
  }, []);

  const set = (k) => (e) => setAddr({ ...addr, [k]: e.target.value });
  const saveAddr = async (e) => { e.preventDefault(); await api('/api/me/address', { method: 'PUT', body: addr }).then(() => setMsg('Address saved')).catch((x) => setMsg(x.message)); };
  const startAdd = () => api('/api/payments/setup-intent', { method: 'POST' }).then((r) => setSecret(r.clientSecret));
  const remove = (id) => api(`/api/payments/methods/${id}`, { method: 'DELETE' }).then(loadMethods);

  return (
    <div className="stack">
      <h2>Account</h2>
      <p className="muted">{user.email}</p>
      <form className="panel" onSubmit={saveAddr}>
        <h3>Saved address</h3>
        <p className="muted small">Encrypted before it is stored.</p>
        <label>Full name<input required value={addr.fullName} onChange={set('fullName')} /></label>
        <label>Address<input required value={addr.line1} onChange={set('line1')} /></label>
        <label>Apartment, suite (optional)<input value={addr.line2} onChange={set('line2')} /></label>
        <div className="row">
          <label>City<input required value={addr.city} onChange={set('city')} /></label>
          <label>State<input required value={addr.state} onChange={set('state')} /></label>
          <label>ZIP<input required value={addr.postalCode} onChange={set('postalCode')} /></label>
        </div>
        <label>Country<input required value={addr.country} onChange={set('country')} /></label>
        <button className="btn">Save address</button> {msg && <span className="muted small">{msg}</span>}
      </form>
      <section className="panel">
        <h3>Saved cards</h3>
        <p className="muted small">Card numbers go straight to Stripe. We only keep the brand and last four digits.</p>
        <ul className="plain">{methods.map((m) => <li key={m.id}><span>{m.brand} ending {m.last4} · expires {m.expMonth}/{m.expYear}</span><button className="link" onClick={() => remove(m.id)}>Remove</button></li>)}</ul>
        {!secret ? <button className="btn" onClick={startAdd}>Add a card</button> : (
          <Elements stripe={stripePromise} options={{ clientSecret: secret }}><AddCard onSaved={() => { setSecret(null); loadMethods(); }} /></Elements>
        )}
      </section>
      <button className="link" onClick={logout}>Sign out</button>
    </div>
  );
}
