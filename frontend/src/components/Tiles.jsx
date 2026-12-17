import { useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { money } from '../api.js';
import { useAuth } from '../auth.jsx';
import { useCart } from '../cart.jsx';

const ORDER = ['NM', 'LP', 'MP', 'DMG'];
const LONG = { NM: 'Near Mint', LP: 'Lightly Played', MP: 'Moderately Played', DMG: 'Damaged' };

function useAdd() {
  const { user } = useAuth();
  const { add } = useCart();
  const nav = useNavigate();
  const [msg, setMsg] = useState('');
  const run = async (type, id) => {
    if (!user) return nav('/login', { state: { from: '/' } });
    try { await add(type, id, 1); setMsg('Added'); } catch (e) { setMsg(e.message); }
    setTimeout(() => setMsg(''), 2200);
  };
  return [run, msg];
}

/** One tile per card printing. The condition chips switch the price and stock shown. */
export function CardTile({ rows }) {
  const sorted = [...rows].sort((a, b) => ORDER.indexOf(a.condition) - ORDER.indexOf(b.condition));
  const [sel, setSel] = useState(sorted[0].id);
  const [add, msg] = useAdd();
  const cur = sorted.find((r) => r.id === sel);
  return (
    <article className="tile">
      <div className="art">{cur.imageUrl ? <img src={cur.imageUrl} alt={cur.name} loading="lazy" /> : <span className="muted">No image</span>}</div>
      <h3>{cur.name}</h3>
      <p className="muted small">{cur.setName}{cur.cardNumber ? ` · #${cur.cardNumber}` : ''}</p>
      <div className="chips" role="radiogroup" aria-label="Condition">
        {sorted.map((r) => (
          <button key={r.id} role="radio" aria-checked={r.id === sel} className={r.id === sel ? 'chip on' : 'chip'} onClick={() => setSel(r.id)}>{r.condition}</button>
        ))}
      </div>
      <p className="small muted">{LONG[cur.condition]} · {cur.quantity} left</p>
      <div className="buy"><strong className="price">{money(cur.price)}</strong>
        <button className="btn" onClick={() => add('CARD', cur.id)}>{msg || 'Add to cart'}</button></div>
    </article>
  );
}

export function GradedTile({ g }) {
  const [add, msg] = useAdd();
  const grade = Number(g.grade);
  const label = `${g.company} ${grade}${g.blackLabel ? ' Black Label' : ''}`;
  return (
    <article className="tile">
      <div className="art">{g.imageUrl ? <img src={g.imageUrl} alt={g.name} loading="lazy" /> : <span className="muted">No image</span>}</div>
      <span className={g.blackLabel ? 'slab black' : 'slab'}>{label}</span>
      <h3>{g.name}</h3>
      <p className="muted small">{g.setName}{g.cardNumber ? ` · #${g.cardNumber}` : ''} · Cert {g.certNumber}</p>
      <div className="buy"><strong className="price">{money(g.price)}</strong>
        <button className="btn" onClick={() => add('GRADED', g.id)}>{msg || 'Add to cart'}</button></div>
    </article>
  );
}

export function MerchTile({ m }) {
  const [add, msg] = useAdd();
  return (
    <article className="tile">
      <div className="art">{m.imageUrl ? <img src={m.imageUrl} alt={m.name} loading="lazy" /> : <span className="muted">No image</span>}</div>
      <h3>{m.name}</h3>
      <p className="muted small">{m.description}</p>
      <p className="small muted">{m.quantity} left</p>
      <div className="buy"><strong className="price">{money(m.price)}</strong>
        <button className="btn" onClick={() => add('MERCH', m.id)}>{msg || 'Add to cart'}</button></div>
    </article>
  );
}
