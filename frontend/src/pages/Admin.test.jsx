import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import Admin from './Admin.jsx';

const PRINTING = { tcgPlayerId: '42360', name: 'Charizard', setName: 'Base Set', cardNumber: '4', rarity: 'Holo Rare', imageUrl: 'https://img/42360.jpg', marketPrice: 300, stock: { NM: { id: 7, quantity: 2 } } };
const PAGE = { items: [PRINTING], total: 1, hasMore: false };

const CATALOG = {
  totalCards: 102, pendingSets: 1, pendingCards: 64, dailyCreditBudget: 15000,
  progress: { running: false, message: 'Idle', setsDone: 0, setsTotal: 0, creditsUsed: 0 },
  sets: [
    { id: 1, name: 'Base Set', cardCount: 102, releaseDate: '1999-01-09', status: 'COMPLETE', cardsDownloaded: 102, note: null },
    { id: 2, name: 'Jungle', cardCount: 64, releaseDate: '1999-06-16', status: 'PENDING', cardsDownloaded: 0, note: null },
  ],
};
let adjustBodies;
let downloads;

function mockApi() {
  adjustBodies = [];
  downloads = [];
  globalThis.fetch = vi.fn(async (url, opts = {}) => {
    const u = String(url);
    const ok = (body) => ({ ok: true, status: 200, text: async () => JSON.stringify(body) });
    if (u === '/api/admin/catalog/status') return ok(CATALOG);
    if (u === '/api/admin/catalog/check-new-sets' && opts.method === 'POST') return ok({ newSets: 1, names: ['Fresh Set'] });
    if (u === '/api/admin/catalog/download' && opts.method === 'POST') { downloads.push(JSON.parse(opts.body)); return ok({ started: true, message: 'Download started' }); }
    if (u.startsWith('/api/admin/catalog/sets')) return ok(['Base Set', 'Jungle']);
    if (u.startsWith('/api/admin/catalog/search')) return ok(PAGE);
    if (u.startsWith('/api/admin/catalog/pricecharting-link')) return ok({ priceChartingId: '6910' });
    if (u.startsWith('/api/admin/graded/suggestion')) return ok({ marketValue: 300, suggestedPrice: 330 });
    if (u === '/api/admin/cards/adjust' && opts.method === 'POST') {
      const body = JSON.parse(opts.body); adjustBodies.push(body);
      const prev = body.condition === 'NM' ? 2 : 0;
      return ok({ id: body.condition === 'NM' ? 7 : 8, quantity: Math.max(0, prev + body.delta), condition: body.condition });
    }
    return ok([]);
  });
}

beforeEach(() => { localStorage.clear(); mockApi(); });
afterEach(() => vi.restoreAllMocks());

const search = async (name = 'charizard') => {
  fireEvent.change(screen.getByPlaceholderText(/e\.g\. charizard/i), { target: { value: name } });
  fireEvent.click(screen.getByRole('button', { name: 'Search' }));
};

describe('admin screens', () => {
  it('renders every tab without crashing', () => {
    render(<MemoryRouter><Admin /></MemoryRouter>);
    for (const tab of ['Singles', 'Graded', 'Other', 'Orders', 'Catalog', 'System']) fireEvent.click(screen.getByRole('button', { name: tab }));
    expect(screen.getByRole('button', { name: 'System' })).toBeTruthy();
  });

  it('lists every printing of a card with the stock you already hold', async () => {
    render(<MemoryRouter><Admin /></MemoryRouter>);
    await search();
    expect(await screen.findByText('Charizard')).toBeTruthy();
    expect(screen.getByText(/Showing 1 of 1 printings/)).toBeTruthy();
    const nm = screen.getByRole('group', { name: 'NM quantity' });
    expect(nm.textContent).toContain('2');
  });

  it('adds one with + and removes one with −', async () => {
    render(<MemoryRouter><Admin /></MemoryRouter>);
    await search();
    await screen.findByText('Charizard');
    fireEvent.click(screen.getByRole('button', { name: 'Add one NM' }));
    await waitFor(() => expect(screen.getByRole('group', { name: 'NM quantity' }).textContent).toContain('3'));
    expect(adjustBodies[0]).toMatchObject({ tcgPlayerId: '42360', condition: 'NM', delta: 1, name: 'Charizard', setName: 'Base Set' });
    fireEvent.click(screen.getByRole('button', { name: 'Remove one NM' }));
    await waitFor(() => expect(adjustBodies[1].delta).toBe(-1));
  });

  it('cannot remove from a condition you have none of', async () => {
    render(<MemoryRouter><Admin /></MemoryRouter>);
    await search();
    await screen.findByText('Charizard');
    expect(screen.getByRole('button', { name: 'Remove one LP' }).disabled).toBe(true);
  });

  it('picking a card for a slab fills the form, matches PriceCharting and shows its value', async () => {
    render(<MemoryRouter><Admin /></MemoryRouter>);
    fireEvent.click(screen.getByRole('button', { name: 'Graded' }));
    await search();
    fireEvent.click(await screen.findByRole('button', { name: 'Use this card' }));
    await waitFor(() => expect(screen.getByDisplayValue('Charizard')).toBeTruthy());
    expect(screen.getByDisplayValue('Base Set')).toBeTruthy();
    expect(await screen.findByText(/\$300\.00/)).toBeTruthy();   // PriceCharting value
    expect(screen.getByText(/\$330\.00/)).toBeTruthy();          // with markup
    expect(screen.getByLabelText(/keep this price in step/i)).toBeTruthy();
  });

  it('shows what is downloaded, what is waiting and what it will cost', async () => {
    render(<MemoryRouter><Admin /></MemoryRouter>);
    fireEvent.click(screen.getByRole('button', { name: 'Catalog' }));
    expect(await screen.findByText('Jungle')).toBeTruthy();
    expect(screen.getByText(/102/, { selector: 'strong' })).toBeTruthy();
    expect(screen.getByText(/costs about/i).textContent).toContain('64');
  });

  it('checks for new sets and starts a download within the credit budget', async () => {
    render(<MemoryRouter><Admin /></MemoryRouter>);
    fireEvent.click(screen.getByRole('button', { name: 'Catalog' }));
    await screen.findByText('Jungle');
    fireEvent.click(screen.getByRole('button', { name: 'Check for new sets' }));
    expect(await screen.findByText(/Found 1 new set: Fresh Set/)).toBeTruthy();
    vi.spyOn(window, 'confirm').mockReturnValue(true);
    fireEvent.click(screen.getByRole('button', { name: 'Download pending sets' }));
    await waitFor(() => expect(downloads[0]).toEqual({ creditBudget: 15000 }));
  });
});
