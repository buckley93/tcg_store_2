import { useEffect, useMemo, useState } from 'react';
import { api } from '../api.js';
import { CardTile, GradedTile, MerchTile } from '../components/Tiles.jsx';

const TABS = [['cards', 'Singles'], ['graded', 'Graded'], ['merch', 'Other']];

export default function Shop() {
  const [tab, setTab] = useState('cards');
  const [q, setQ] = useState('');
  const [set, setSet] = useState('');
  const [sets, setSets] = useState([]);
  const [items, setItems] = useState([]);
  const [err, setErr] = useState('');
  const [loading, setLoading] = useState(true);

  // the "browse by set" list for singles and slabs
  useEffect(() => {
    setSet(''); setSets([]);
    if (tab === 'merch') return;
    let live = true;
    api(`/api/${tab}/sets`).then((r) => live && setSets(r)).catch(() => {});
    return () => { live = false; };
  }, [tab]);

  useEffect(() => {
    setLoading(true);
    let live = true;
    const t = setTimeout(() => {
      const path = tab === 'merch' ? '/api/merch' : `/api/${tab}?q=${encodeURIComponent(q)}&set=${encodeURIComponent(set)}`;
      api(path).then((d) => { if (live) { setItems(d); setErr(''); } }).catch((e) => live && setErr(e.message)).finally(() => live && setLoading(false));
    }, 200);
    return () => { live = false; clearTimeout(t); };
  }, [tab, q, set]);

  const groups = useMemo(() => {
    if (tab !== 'cards') return [];
    const map = new Map();
    items.forEach((r) => { const k = `${r.tcgPlayerId}|${r.variant}`; map.set(k, [...(map.get(k) || []), r]); });
    return [...map.values()];
  }, [items, tab]);

  const filtered = tab === 'cards' ? [] : tab === 'merch' ? items.filter((i) => i.name.toLowerCase().includes(q.toLowerCase())) : items;

  return (
    <>
      <section className="hero">
        <h1>Pokémon cards, priced fresh every morning.</h1>
        <p>Singles by condition, graded slabs and a little merch. Prices follow the market daily.</p>
      </section>
      <div className="toolbar">
        <div className="tabs" role="tablist">
          {TABS.map(([k, label]) => (
            <button key={k} role="tab" aria-selected={tab === k} className={tab === k ? 'tab on' : 'tab'} onClick={() => setTab(k)}>{label}</button>
          ))}
        </div>
        <div style={{ display: 'flex', gap: '.5rem', flex: 1, justifyContent: 'flex-end', flexWrap: 'wrap' }}>
          {sets.length > 0 && (
            <select aria-label="Browse by set" value={set} onChange={(e) => setSet(e.target.value)} style={{ maxWidth: 240 }}>
              <option value="">All sets</option>
              {sets.map((s) => <option key={s.name} value={s.name}>{s.name} ({s.count})</option>)}
            </select>
          )}
          <input className="search" type="search" placeholder={tab === 'merch' ? 'Search by name' : 'Search by name or set'} value={q} onChange={(e) => setQ(e.target.value)} />
        </div>
      </div>
      {err && <p className="error">{err}</p>}
      {loading ? <p className="muted pad">Loading…</p> : (
        <div className="grid">
          {tab === 'cards' && groups.map((rows) => <CardTile key={rows[0].tcgPlayerId + rows[0].variant} rows={rows} />)}
          {tab === 'graded' && filtered.map((g) => <GradedTile key={g.id} g={g} />)}
          {tab === 'merch' && filtered.map((m) => <MerchTile key={m.id} m={m} />)}
        </div>
      )}
      {!loading && !err && (tab === 'cards' ? groups.length : filtered.length) === 0 && <p className="muted pad">Nothing here yet. Try a different search or check back soon.</p>}
    </>
  );
}
