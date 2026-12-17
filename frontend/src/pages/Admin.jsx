import { useEffect, useState } from 'react';
import { api, money } from '../api.js';

const TABS = [['cards', 'Singles'], ['graded', 'Graded'], ['merch', 'Other'], ['orders', 'Orders'], ['catalog', 'Catalog'], ['system', 'System']];
const CONDITIONS = ['NM', 'LP', 'MP', 'DMG'];

export default function Admin() {
  const [tab, setTab] = useState('cards');
  return (
    <div className="stack">
      <h2>Admin</h2>
      <div className="tabs">{TABS.map(([k, l]) => <button key={k} className={tab === k ? 'tab on' : 'tab'} onClick={() => setTab(k)}>{l}</button>)}</div>
      {tab === 'cards' && <Cards />}
      {tab === 'graded' && <Graded />}
      {tab === 'merch' && <Merch />}
      {tab === 'orders' && <AdminOrders />}
      {tab === 'catalog' && <CatalogTab />}
      {tab === 'system' && <System />}
    </div>
  );
}

const SET_PILL = { COMPLETE: 'ok', PENDING: 'warn', FAILED: 'bad', SKIPPED: '' };

/** The local copy of every card: see what's downloaded, spot new sets, download. */
function CatalogTab() {
  const [st, setSt] = useState(null);
  const [err, setErr] = useState('');
  const [note, setNote] = useState('');
  const load = () => api('/api/admin/catalog/status').then((r) => { setSt(r); setErr(''); }).catch((e) => setErr(e.message));
  useEffect(() => { load(); }, []);
  const running = st?.progress?.running;
  useEffect(() => {
    if (!running) return;
    const t = setInterval(load, 3000);
    return () => clearInterval(t);
  }, [running]);

  const post = async (path, body) => { try { return await api(path, { method: 'POST', body }); } catch (x) { setErr(x.message); return null; } };
  const check = async () => {
    setNote('Checking for new sets…');
    const r = await post('/api/admin/catalog/check-new-sets');
    if (r) setNote(r.newSets === 0 ? 'No new sets.' : `Found ${r.newSets} new set${r.newSets > 1 ? 's' : ''}: ${r.names.join(', ')}`);
    load();
  };
  const downloadAll = async () => {
    const budget = st.dailyCreditBudget;
    if (!confirm(`Download pending sets, newest first, using up to ${budget.toLocaleString()} price-provider credits? This can take a while and keeps running if you leave this page.`)) return;
    const r = await post('/api/admin/catalog/download', { creditBudget: budget });
    if (r) setNote(r.message);
    load();
  };
  const downloadOne = async (set) => {
    if (!confirm(`Download "${set.name}"${set.cardCount ? ` (about ${set.cardCount} credits)` : ''}?`)) return;
    const r = await post(`/api/admin/catalog/sets/${set.id}/download`);
    if (r) setNote(r.message);
    load();
  };
  const skip = async (set, skipped) => { await post(`/api/admin/catalog/sets/${set.id}/skip`, { skipped }); load(); };

  if (!st) return err ? <p className="error">{err}</p> : <p className="muted">Loading…</p>;
  const days = st.dailyCreditBudget > 0 ? Math.ceil(st.pendingCards / st.dailyCreditBudget) : 0;
  return (
    <>
      <section className="panel">
        <h3>Card catalog</h3>
        <p className="muted small">A copy of every card kept in your own database, so searching when you add stock is instant and costs nothing. New sets are checked for every day{' '}and downloaded automatically.</p>
        {st.sets.length === 0 && <p className="notice">Start here: press <strong>Check for new sets</strong> to load the list of sets. That downloads no cards. It then shows exactly how many credits a full download will cost, and you press <strong>Download pending sets</strong> when you're ready.</p>}
        <p><strong>{st.totalCards.toLocaleString()}</strong> cards downloaded · <strong>{st.pendingSets}</strong> set{st.pendingSets === 1 ? '' : 's'} waiting ({st.pendingCards.toLocaleString()} cards)</p>
        {st.pendingCards > 0 && <p className="notice">Downloading what's waiting costs about <strong>{st.pendingCards.toLocaleString()}</strong> price-provider credits (1 per card). A run uses at most {st.dailyCreditBudget.toLocaleString()} credits, so this takes about {days} day{days === 1 ? '' : 's'}; it continues by itself each morning. Free accounts only get 100 credits a day, so you need a paid plan for this.</p>}
        <div className="between">
          <span>
            <button className="btn" onClick={downloadAll} disabled={running || st.pendingSets === 0}>{running ? 'Downloading…' : 'Download pending sets'}</button>{' '}
            <button className="btn ghost" onClick={check} disabled={running}>Check for new sets</button>
          </span>
          <span className="muted small">{note}</span>
        </div>
        {st.progress && st.progress.message && st.progress.message !== 'Idle' && (
          <p className={running ? 'notice' : 'muted small'} role="status">{st.progress.message}{running && st.progress.setsTotal ? ` (${st.progress.setsDone} of ${st.progress.setsTotal} sets, about ${st.progress.creditsUsed} credits)` : ''}</p>
        )}
        {err && <p className="error">{err}</p>}
      </section>
      <div className="scroll"><table><thead><tr><th>Set</th><th>Released</th><th>Cards</th><th>Status</th><th></th></tr></thead>
        <tbody>{st.sets.map((x) => (
          <tr key={x.id}>
            <td>{x.name}{x.note && <div className="muted small">{x.note}</div>}</td>
            <td>{x.releaseDate || ''}</td>
            <td>{x.cardsDownloaded}{x.cardCount ? ` / ${x.cardCount}` : ''}</td>
            <td><span className={`pill ${SET_PILL[x.status] || ''}`}>{x.status.toLowerCase()}</span></td>
            <td className="nowrap">
              {x.status !== 'SKIPPED' && <button className="link" disabled={running} onClick={() => downloadOne(x)}>{x.status === 'COMPLETE' ? 'Re-download' : 'Download'}</button>}{' '}
              <button className="link" disabled={running} onClick={() => skip(x, x.status !== 'SKIPPED')}>{x.status === 'SKIPPED' ? 'Include' : 'Skip'}</button>
            </td>
          </tr>))}
        </tbody></table></div>
    </>
  );
}

function useList(path) {
  const [rows, setRows] = useState([]);
  const [err, setErr] = useState('');
  const load = () => api(path).then((r) => { setRows(r); setErr(''); }).catch((e) => { setErr(e.message); });
  useEffect(() => { load(); }, [path]);
  return [rows, load, err, setErr];
}

/** Type a card name (and optionally pick a set) and page through every printing ever made. */
function useCatalog() {
  const [q, setQ] = useState('');
  const [set, setSet] = useState('');
  const [sets, setSets] = useState([]);
  const [items, setItems] = useState([]);
  const [hasMore, setHasMore] = useState(false);
  const [total, setTotal] = useState(0);
  const [busy, setBusy] = useState(false);
  const [err, setErr] = useState('');
  const [searched, setSearched] = useState(false);
  useEffect(() => { api('/api/admin/catalog/sets').then(setSets).catch(() => {}); }, []);

  const run = async (offset) => {
    if (q.trim().length < 2 && !set) { setErr('Type at least 2 letters of the card name, or choose a set.'); return; }
    setBusy(true); setErr('');
    try {
      const r = await api(`/api/admin/catalog/search?q=${encodeURIComponent(q.trim())}&set=${encodeURIComponent(set)}&offset=${offset}`);
      setItems((prev) => (offset === 0 ? r.items : [...prev, ...r.items]));
      setHasMore(r.hasMore); setTotal(r.total); setSearched(true);
    } catch (x) { setErr(x.message); } finally { setBusy(false); }
  };
  return { q, setQ, set, setSet, sets, items, hasMore, total, busy, err, searched, search: () => run(0), more: () => run(items.length), count: items.length };
}

function SearchBar({ c }) {
  return (
    <form onSubmit={(e) => { e.preventDefault(); c.search(); }}>
      <div className="row" style={{ alignItems: 'end' }}>
        <label>Card name<input value={c.q} onChange={(e) => c.setQ(e.target.value)} placeholder="e.g. charizard" /></label>
        <label>Set (optional)
          <select value={c.set} onChange={(e) => c.setSet(e.target.value)}>
            <option value="">All sets</option>
            {c.sets.map((s) => <option key={s} value={s}>{s}</option>)}
          </select>
        </label>
        <button className="btn" disabled={c.busy} style={{ marginBottom: '.6rem' }}>{c.busy ? 'Searching…' : 'Search'}</button>
      </div>
      {c.err && <p className="error small">{c.err}</p>}
      {c.searched && !c.err && <p className="muted small">{c.total === 0 ? 'No cards found. Try fewer letters.' : `Showing ${c.count} of ${c.total} printings.`}</p>}
    </form>
  );
}

function Thumb({ url, name }) {
  return url ? <img src={url} alt="" width="48" style={{ borderRadius: 6 }} loading="lazy" /> : <span className="muted small">{name?.[0]}</span>;
}

function Stepper({ label, value, onMinus, onPlus, busy }) {
  return (
    <div className="stepper" role="group" aria-label={`${label} quantity`}>
      <button type="button" aria-label={`Remove one ${label}`} disabled={busy || value <= 0} onClick={onMinus}>−</button>
      <span style={{ minWidth: 22, textAlign: 'center' }}>{value}</span>
      <button type="button" aria-label={`Add one ${label}`} disabled={busy} onClick={onPlus}>+</button>
    </div>
  );
}

/** One printing, with a −/+ stepper for each condition. Adding a condition you don't stock yet creates it. */
function PrintingRow({ p, onChanged }) {
  const [stock, setStock] = useState(p.stock || {});
  const [busy, setBusy] = useState(false);
  const [msg, setMsg] = useState('');

  const send = async (condition, delta, price) => {
    const body = { tcgPlayerId: p.tcgPlayerId, condition, delta, name: p.name, setName: p.setName, cardNumber: p.cardNumber, imageUrl: p.imageUrl, price: price ?? null };
    const v = await api('/api/admin/cards/adjust', { method: 'POST', body });
    setStock((s) => ({ ...s, [condition]: { id: v.id, quantity: v.quantity } }));
    onChanged?.();
  };
  const adjust = async (condition, delta) => {
    setBusy(true); setMsg('');
    try { await send(condition, delta); }
    catch (x) {
      if (/enter a price manually/i.test(x.message)) {
        const price = Number(prompt(`There is no ${condition} price for this card yet. What price should it sell for?`));
        if (price > 0) { try { await send(condition, delta, price); } catch (y) { setMsg(y.message); } }
      } else setMsg(x.message);
    } finally { setBusy(false); }
  };

  return (
    <li style={{ display: 'flex', gap: '.8rem', alignItems: 'center', flexWrap: 'wrap', padding: '.6rem 0', borderBottom: '1px solid var(--line)' }}>
      <Thumb url={p.imageUrl} name={p.name} />
      <div className="grow" style={{ minWidth: 160 }}>
        <strong>{p.name}</strong> <span className="muted small">#{p.cardNumber}</span>
        <div className="muted small">{p.setName}{p.rarity ? ` · ${p.rarity}` : ''}{p.marketPrice != null ? ` · market ${money(p.marketPrice)}` : ''}</div>
        {msg && <div className="error small">{msg}</div>}
      </div>
      <div style={{ display: 'flex', gap: '.9rem', flexWrap: 'wrap' }}>
        {CONDITIONS.map((cond) => (
          <div key={cond} style={{ textAlign: 'center' }}>
            <div className="small muted">{cond}</div>
            <Stepper label={cond} value={stock[cond]?.quantity ?? 0} busy={busy} onMinus={() => adjust(cond, -1)} onPlus={() => adjust(cond, 1)} />
          </div>
        ))}
      </div>
    </li>
  );
}

function Cards() {
  const [rows, load, err, setErr] = useList('/api/admin/cards');
  const c = useCatalog();
  const [f, setF] = useState({ tcgPlayerId: '', condition: 'NM', quantity: 1, price: '' });
  const [note, setNote] = useState('');
  const set = (k) => (e) => setF({ ...f, [k]: e.target.value });

  const addById = async (e) => {
    e.preventDefault();
    try {
      await api('/api/admin/cards', { method: 'POST', body: { ...f, quantity: Number(f.quantity), price: f.price === '' ? null : Number(f.price), variant: null } });
      setF({ ...f, tcgPlayerId: '', price: '' }); load();
    } catch (x) { setErr(x.message); }
  };
  const refresh = async () => {
    setNote('Refreshing prices…');
    try { const r = await api('/api/admin/cards/refresh-prices', { method: 'POST' }); setNote(`${r.updated} singles updated${r.slabsUpdated ? `, ${r.slabsUpdated} slabs updated` : ''}`); load(); }
    catch (x) { setNote(x.message); }
  };

  return (
    <>
      <section className="panel">
        <h3>Add singles by name</h3>
        <p className="muted small">Search for a card, then use + and − under each condition to add or remove copies. The first + for a condition creates it and looks up its price.</p>
        <SearchBar c={c} />
        {c.items.length > 0 && (
          <ul className="plain" style={{ maxHeight: 520, overflowY: 'auto' }}>
            {c.items.map((p) => <PrintingRow key={p.tcgPlayerId} p={p} onChanged={load} />)}
          </ul>
        )}
        {c.hasMore && <button type="button" className="btn ghost" onClick={c.more} disabled={c.busy}>Load more</button>}
      </section>

      <details className="panel">
        <summary>Add by TCGplayer id instead (advanced)</summary>
        <form onSubmit={addById}>
          <p className="muted small">The id is the number in the card's TCGplayer address, e.g. tcgplayer.com/product/<b>42360</b>/…</p>
          <div className="row">
            <label>TCGplayer id<input required value={f.tcgPlayerId} onChange={set('tcgPlayerId')} placeholder="42360" /></label>
            <label>Condition<select value={f.condition} onChange={set('condition')}>{CONDITIONS.map((x) => <option key={x}>{x}</option>)}</select></label>
            <label>Quantity<input type="number" min="1" value={f.quantity} onChange={set('quantity')} /></label>
            <label>Price (optional)<input type="number" step="0.01" min="0" value={f.price} onChange={set('price')} /></label>
          </div>
          <button className="btn">Add</button>
        </form>
      </details>

      {err && <p className="error">{err}</p>}
      <div className="between"><h3>Inventory</h3><span><button className="btn ghost" onClick={refresh}>Refresh prices now</button> <span className="muted small">{note}</span></span></div>
      <div className="scroll"><table><thead><tr><th>Card</th><th>Cond.</th><th>Price</th><th>Qty</th><th>Lock price</th><th></th></tr></thead>
        <tbody>{rows.map((r) => <CardRow key={r.id} r={r} onChange={load} onError={setErr} />)}</tbody></table></div>
    </>
  );
}

function CardRow({ r, onChange, onError }) {
  const [price, setPrice] = useState(r.price);
  const [qty, setQty] = useState(r.quantity);
  const [lock, setLock] = useState(r.priceLocked);
  const [busy, setBusy] = useState(false);
  const step = async (delta) => {
    setBusy(true);
    try { const v = await api(`/api/admin/cards/${r.id}/adjust`, { method: 'POST', body: { delta } }); setQty(v.quantity); } catch (x) { onError(x.message); } finally { setBusy(false); }
  };
  const save = async () => {
    try {
      await api(`/api/admin/cards/${r.id}`, { method: 'PATCH', body: { price: Number(price) !== Number(r.price) ? Number(price) : null, priceLocked: lock } });
      onChange();
    } catch (x) { onError(x.message); }
  };
  const del = async () => { if (confirm(`Delete ${r.name} (${r.condition})?`)) { await api(`/api/admin/cards/${r.id}`, { method: 'DELETE' }); onChange(); } };
  return (
    <tr>
      <td>{r.name}<div className="muted small">{r.setName} · #{r.cardNumber} · {r.tcgPlayerId}</div></td>
      <td>{r.condition}</td>
      <td><input className="mini" type="number" step="0.01" value={price} onChange={(e) => setPrice(e.target.value)} /></td>
      <td><Stepper label={`${r.name} ${r.condition}`} value={qty} busy={busy} onMinus={() => step(-1)} onPlus={() => step(1)} /></td>
      <td><input type="checkbox" checked={lock} onChange={(e) => setLock(e.target.checked)} aria-label="Lock price" /></td>
      <td className="nowrap"><button className="btn small" onClick={save}>Save price</button> <button className="link" onClick={del}>Delete</button></td>
    </tr>
  );
}

/** Search every printing, then choose one to fill the slab form. */
function SlabPicker({ onPick }) {
  const c = useCatalog();
  return (
    <div className="stack">
      <SearchBar c={c} />
      {c.items.length > 0 && (
        <ul className="plain" style={{ maxHeight: 340, overflowY: 'auto' }}>
          {c.items.map((p) => (
            <li key={p.tcgPlayerId} style={{ alignItems: 'center', gap: '.7rem' }}>
              <span style={{ display: 'flex', alignItems: 'center', gap: '.7rem' }}><Thumb url={p.imageUrl} name={p.name} />
                <span>{p.name} <span className="muted small">#{p.cardNumber} · {p.setName}{p.rarity ? ` · ${p.rarity}` : ''}</span></span></span>
              <button type="button" className="link" onClick={() => onPick(p)}>Use this card</button>
            </li>
          ))}
        </ul>
      )}
      {c.hasMore && <button type="button" className="btn ghost" onClick={c.more} disabled={c.busy}>Load more</button>}
    </div>
  );
}

function Graded() {
  const [rows, load, err, setErr] = useList('/api/admin/graded');
  const blank = { name: '', setName: '', cardNumber: '', imageUrl: '', company: 'PSA', certNumber: '', grade: 10, blackLabel: false, price: '', priceChartingId: '', autoPrice: false };
  const [f, setF] = useState(blank);
  const [chosen, setChosen] = useState('');
  const [linkNote, setLinkNote] = useState('');
  const [suggestion, setSuggestion] = useState(null);   // { marketValue, suggestedPrice } or { none: true }
  const set = (k) => (e) => setF({ ...f, [k]: e.target.type === 'checkbox' ? e.target.checked : e.target.value });
  const canBlack = f.company === 'BGS' && Number(f.grade) === 10;
  const black = canBlack && f.blackLabel;

  // ask PriceCharting what this grade is worth whenever the card, grader or grade changes
  useEffect(() => {
    setSuggestion(null);
    if (!f.priceChartingId || !(Number(f.grade) >= 1)) return;
    let live = true;
    api(`/api/admin/graded/suggestion?priceChartingId=${f.priceChartingId}&company=${f.company}&grade=${f.grade}&blackLabel=${black}`)
      .then((s) => live && setSuggestion(s)).catch(() => live && setSuggestion({ none: true }));
    return () => { live = false; };
  }, [f.priceChartingId, f.company, f.grade, black]);

  const pick = async (p) => {
    setChosen(`${p.name} #${p.cardNumber} · ${p.setName}`);
    setLinkNote('Matching on PriceCharting…');
    setF((cur) => ({ ...cur, name: p.name, setName: p.setName || '', cardNumber: p.cardNumber || '', imageUrl: p.imageUrl || '', priceChartingId: '', autoPrice: false }));
    try {
      const r = await api(`/api/admin/catalog/pricecharting-link?tcgPlayerId=${encodeURIComponent(p.tcgPlayerId)}&name=${encodeURIComponent(p.name)}&set=${encodeURIComponent(p.setName || '')}&number=${encodeURIComponent(p.cardNumber || '')}`);
      setF((cur) => ({ ...cur, priceChartingId: r.priceChartingId || '' }));
      setLinkNote(r.priceChartingId ? '' : "Couldn't match this card on PriceCharting, so enter the price by hand.");
    } catch { setLinkNote("PriceCharting isn't available, so enter the price by hand."); }
  };

  const add = async (e) => {
    e.preventDefault();
    try {
      await api('/api/admin/graded', { method: 'POST', body: { ...f, grade: Number(f.grade), price: f.price === '' ? null : Number(f.price), blackLabel: black, priceChartingId: f.priceChartingId || null, autoPrice: f.autoPrice && !!f.priceChartingId } });
      setF({ ...f, certNumber: '', price: f.autoPrice ? '' : f.price });   // keep the card, grade and price ready for the next slab
      load(); setErr('');
    } catch (x) { setErr(x.message); }
  };
  const del = async (id) => { if (confirm('Remove this slab?')) { await api(`/api/admin/graded/${id}`, { method: 'DELETE' }); load(); } };
  return (
    <>
      <form className="panel" onSubmit={add}>
        <h3>Add a graded card</h3>
        <p className="muted small">Each slab is one item with its own cert number. Search for the card, enter the grader, grade and cert, and add it. The card, grade and price stay filled in so you can add the next slab of the same card with just a new cert number.</p>
        <SlabPicker onPick={pick} />
        {chosen && <p className="notice">Selected: <strong>{chosen}</strong> <button type="button" className="link" onClick={() => { setF(blank); setChosen(''); setLinkNote(''); }}>Clear</button></p>}
        {linkNote && <p className="muted small">{linkNote}</p>}
        <div className="row">
          <label>Name<input required value={f.name} onChange={set('name')} /></label>
          <label>Set<input value={f.setName} onChange={set('setName')} /></label>
          <label>Number<input value={f.cardNumber} onChange={set('cardNumber')} /></label>
        </div>
        <div className="row">
          <label>Company<select value={f.company} onChange={set('company')}><option>PSA</option><option>TAG</option><option>BGS</option></select></label>
          <label>Cert number<input required value={f.certNumber} onChange={set('certNumber')} /></label>
          <label>Grade<input type="number" step="0.5" min="1" max="10" value={f.grade} onChange={set('grade')} /></label>
          <label>Price{f.autoPrice ? ' (set automatically)' : ''}<input type="number" step="0.01" min="0.01" required={!f.autoPrice} disabled={f.autoPrice} value={f.price} onChange={set('price')} /></label>
        </div>
        {canBlack && <label className="check"><input type="checkbox" checked={f.blackLabel} onChange={set('blackLabel')} /> Black Label</label>}
        {f.priceChartingId && (
          <div className="notice">
            {suggestion === null && 'Checking PriceCharting…'}
            {suggestion?.none && 'PriceCharting has no value for this grade yet. Enter a price by hand.'}
            {suggestion?.suggestedPrice != null && <>PriceCharting value for {f.company} {Number(f.grade)}{black ? ' Black Label' : ''}: <strong>{money(suggestion.marketValue)}</strong>. Your price with markup: <strong>{money(suggestion.suggestedPrice)}</strong>. {' '}
              <button type="button" className="link" onClick={() => setF({ ...f, price: suggestion.suggestedPrice, autoPrice: false })}>Use as my price</button></>}
          </div>
        )}
        {f.priceChartingId && <label className="check"><input type="checkbox" checked={f.autoPrice} disabled={suggestion?.none} onChange={set('autoPrice')} /> Keep this price in step with PriceCharting every day</label>}
        <label>Image URL<input value={f.imageUrl} onChange={set('imageUrl')} /></label>
        <button className="btn">Add slab</button>
      </form>
      {err && <p className="error">{err}</p>}
      <div className="scroll"><table><thead><tr><th>Card</th><th>Slab</th><th>Cert</th><th>Price</th><th>Status</th><th></th></tr></thead>
        <tbody>{rows.map((g) => <tr key={g.id}><td>{g.name}<div className="muted small">{g.setName} · #{g.cardNumber}</div></td><td>{g.company} {Number(g.grade)}{g.blackLabel ? ' Black Label' : ''}</td><td>{g.certNumber}</td>
          <td>{money(g.price)}{g.autoPrice && <div className="muted small">auto{g.priceUpdatedAt ? ` · ${new Date(g.priceUpdatedAt).toLocaleDateString()}` : ''}</div>}</td>
          <td>{g.sold ? 'Sold' : 'Available'}</td><td><button className="link" onClick={() => del(g.id)}>Remove</button></td></tr>)}</tbody></table></div>
    </>
  );
}

function Merch() {
  const [rows, load, err, setErr] = useList('/api/admin/merch');
  const blank = { name: '', description: '', imageUrl: '', category: 'OTHER', price: '', quantity: 1 };
  const [f, setF] = useState(blank);
  const set = (k) => (e) => setF({ ...f, [k]: e.target.value });
  const add = async (e) => {
    e.preventDefault();
    try { await api('/api/admin/merch', { method: 'POST', body: { ...f, price: Number(f.price), quantity: Number(f.quantity) } }); setF(blank); load(); } catch (x) { setErr(x.message); }
  };
  const update = async (m, patch) => { try { await api(`/api/admin/merch/${m.id}`, { method: 'PUT', body: { ...m, ...patch } }); load(); } catch (x) { setErr(x.message); } };
  const del = async (id) => { if (confirm('Delete this item?')) { await api(`/api/admin/merch/${id}`, { method: 'DELETE' }); load(); } };
  return (
    <>
      <form className="panel" onSubmit={add}>
        <h3>Add other merchandise</h3>
        <div className="row"><label>Name<input required value={f.name} onChange={set('name')} /></label>
          <label>Price<input required type="number" step="0.01" min="0.01" value={f.price} onChange={set('price')} /></label>
          <label>Quantity<input type="number" min="0" value={f.quantity} onChange={set('quantity')} /></label></div>
        <label>Description<input value={f.description} onChange={set('description')} /></label>
        <label>Image URL<input value={f.imageUrl} onChange={set('imageUrl')} /></label>
        <button className="btn">Add item</button>
      </form>
      {err && <p className="error">{err}</p>}
      <div className="scroll"><table><thead><tr><th>Item</th><th>Price</th><th>Qty</th><th></th></tr></thead>
        <tbody>{rows.map((m) => (
          <tr key={m.id}><td>{m.name}</td>
            <td><input className="mini" type="number" step="0.01" defaultValue={m.price} onBlur={(e) => Number(e.target.value) !== Number(m.price) && update(m, { price: Number(e.target.value) })} /></td>
            <td><input className="mini" type="number" min="0" defaultValue={m.quantity} onBlur={(e) => Number(e.target.value) !== m.quantity && update(m, { quantity: Number(e.target.value) })} /></td>
            <td><button className="link" onClick={() => del(m.id)}>Delete</button></td></tr>))}</tbody></table></div>
    </>
  );
}

function AdminOrders() {
  const [rows, load, err, setErr] = useList('/api/admin/orders');
  const ship = async (id, body) => { try { await api(`/api/admin/orders/${id}/ship`, { method: 'POST', body }); load(); } catch (x) { setErr(x.message); } };
  const buyLabel = (o) => { if (confirm(`Buy the ${o.shippingCarrier} ${o.shippingService} label for order #${o.id} and mark it shipped? The customer will be emailed.`)) ship(o.id, { buyLabel: true }); };
  const refund = async (o) => {
    const left = Number(o.total) - Number(o.refundedAmount || 0);
    const input = prompt(`Refund how much for order #${o.id}? Leave blank to refund the remaining ${money(left)}.`);
    if (input === null) return;
    const amount = input.trim() === '' ? null : Number(input);
    if (amount !== null && (!(amount > 0) || amount > left)) { setErr('Enter an amount between $0.01 and ' + money(left)); return; }
    const full = amount === null || amount >= left;
    const restock = full && confirm('Put the items back in stock? (OK = restock, Cancel = leave stock as is)');
    if (!confirm(`Refund ${money(amount ?? left)} to the customer's card${restock ? ' and restock the items' : ''}? This cannot be undone.`)) return;
    try { await api(`/api/admin/orders/${o.id}/refund`, { method: 'POST', body: { amount, restock } }); load(); } catch (x) { setErr(x.message); }
  };
  const manual = (o) => {
    const trackingNumber = prompt('Tracking number (the customer will be emailed):'); if (!trackingNumber) return;
    const carrier = prompt('Carrier (e.g. USPS)', o.shippingCarrier || '') || '';
    ship(o.id, { buyLabel: false, carrier, trackingNumber });
  };
  return (
    <>
      {err && <p className="error">{err}</p>}
      {rows.map((o) => (
        <article className="panel" key={o.id}>
          <header className="between"><strong>Order #{o.id} · {o.customerEmail}</strong><span className={`pill ${o.status === 'FULFILLED' ? 'ok' : o.status === 'PROCESSING' ? 'info' : o.status === 'CANCELLED' ? 'bad' : 'warn'}`}>{o.status.replace('_', ' ').toLowerCase()}</span></header>
          <ul className="plain">{o.items.map((i, n) => <li key={n}><span>{i.quantity} × {i.description}</span><span>{money(i.unitPrice * i.quantity)}</span></li>)}</ul>
          <pre className="addr">{o.shippingAddress}</pre>
          {Number(o.refundedAmount) > 0 && <p className="small"><strong>Refunded {money(o.refundedAmount)}</strong></p>}
          <p className="small muted">Customer chose {o.shippingCarrier} {o.shippingService} ({money(o.shipping)}) · tax {money(o.tax)}</p>
          {o.trackingNumber && <p className="small">Tracking {o.trackingUrl ? <a href={o.trackingUrl} target="_blank" rel="noreferrer">{o.trackingNumber}</a> : o.trackingNumber}{o.labelUrl && <> · <a href={o.labelUrl} target="_blank" rel="noreferrer">Print label</a></>}</p>}
          <div className="between"><strong>{money(o.total)}</strong>
            {(o.status === 'PROCESSING' || o.status === 'FULFILLED') && <button className="link" onClick={() => refund(o)}>Refund</button>}
            {o.status === 'PROCESSING' && <span><button className="btn" onClick={() => buyLabel(o)}>Buy label and ship</button> <button className="link" onClick={() => manual(o)}>Ship with my own tracking number</button></span>}</div>
        </article>
      ))}
    </>
  );
}

function System() {
  const [rows, , err] = useList('/api/admin/system');
  return (
    <>
      <p className="muted small">Last run of each background job since the server started. A failed price update also emails you.</p>
      {err && <p className="error">{err}</p>}
      {rows.length === 0 && <p className="muted">No jobs have run since the last restart. The price update runs daily at 04:00 server time.</p>}
      <div className="scroll"><table><thead><tr><th>Job</th><th>Last run</th><th>Result</th><th>Details</th></tr></thead>
        <tbody>{rows.map((r) => <tr key={r.job}><td>{r.job}</td><td>{new Date(r.at).toLocaleString()}</td>
          <td><span className={r.ok ? 'pill ok' : 'pill bad'}>{r.ok ? 'OK' : 'Failed'}</span></td><td>{r.message}</td></tr>)}</tbody></table></div>
    </>
  );
}
