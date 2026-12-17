import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import App from './App.jsx';
import { AuthProvider } from './auth.jsx';
import { CartProvider } from './cart.jsx';

vi.mock('@stripe/stripe-js', () => ({ loadStripe: () => Promise.resolve(null) }));

const CARDS = [
  { id: 1, tcgPlayerId: '42360', name: 'Charizard', setName: 'Base Set', cardNumber: '4', imageUrl: null, variant: 'auto', condition: 'NM', price: 300, quantity: 2 },
  { id: 2, tcgPlayerId: '42360', name: 'Charizard', setName: 'Base Set', cardNumber: '4', imageUrl: null, variant: 'auto', condition: 'LP', price: 250, quantity: 1 },
];

function mockApi(routes) {
  globalThis.fetch = vi.fn(async (url) => {
    const path = String(url).split('?')[0];
    const body = routes[path];
    if (body === undefined) return { ok: false, status: 404, text: async () => JSON.stringify({ error: 'not found' }) };
    return { ok: true, status: 200, text: async () => JSON.stringify(body) };
  });
}

function renderAt(path) {
  return render(
    <MemoryRouter initialEntries={[path]}>
      <AuthProvider><CartProvider><App /></CartProvider></AuthProvider>
    </MemoryRouter>
  );
}

beforeEach(() => { localStorage.clear(); });
afterEach(() => { vi.restoreAllMocks(); });

describe('storefront smoke tests (signed out)', () => {
  it('renders the shop instead of a blank page', async () => {
    mockApi({ '/api/cards': CARDS });
    renderAt('/');
    expect(await screen.findByText(/priced fresh every morning/i)).toBeTruthy();
    expect(await screen.findByText('Charizard')).toBeTruthy();
  });

  it('shows the condition chips for a card', async () => {
    mockApi({ '/api/cards': CARDS });
    renderAt('/');
    await screen.findByText('Charizard');
    expect(screen.getByRole('radio', { name: 'NM' })).toBeTruthy();
    expect(screen.getByRole('radio', { name: 'LP' })).toBeTruthy();
  });

  it('shows an empty-state message when there are no cards', async () => {
    mockApi({ '/api/cards': [] });
    renderAt('/');
    await waitFor(() => expect(screen.getByText(/nothing here yet/i)).toBeTruthy());
  });

  it('lets shoppers browse singles by set', async () => {
    mockApi({ '/api/cards': CARDS, '/api/cards/sets': [{ name: 'Base Set', count: 1 }, { name: 'Jungle', count: 4 }] });
    renderAt('/');
    const select = await screen.findByLabelText('Browse by set');
    fireEvent.change(select, { target: { value: 'Jungle' } });
    await waitFor(() => expect(globalThis.fetch.mock.calls.some(([u]) => String(u).includes('set=Jungle'))).toBe(true));
  });

  it('renders the sign-in page, with a forgot-password link', async () => {
    mockApi({});
    renderAt('/login');
    expect(await screen.findByRole('heading', { name: /sign in/i })).toBeTruthy();
    expect(screen.getByText(/forgot your password/i)).toBeTruthy();
  });

  it('renders the legal pages', async () => {
    mockApi({});
    renderAt('/privacy');
    expect(await screen.findByRole('heading', { name: /privacy policy/i })).toBeTruthy();
  });

  it('sends signed-out visitors away from the cart', async () => {
    mockApi({});
    renderAt('/cart');
    expect(await screen.findByRole('heading', { name: /sign in/i })).toBeTruthy();
  });
});
