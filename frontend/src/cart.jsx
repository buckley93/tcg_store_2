import { createContext, useCallback, useContext, useEffect, useState } from 'react';
import { api } from './api.js';
import { useAuth } from './auth.jsx';

const CartCtx = createContext(null);
export const useCart = () => useContext(CartCtx);
const EMPTY = { lines: [], subtotal: 0, shipping: 0, total: 0 };

/** The cart lives on the server, so it is the same on every device the customer signs in on. */
export function CartProvider({ children }) {
  const { user } = useAuth();
  const [cart, setCart] = useState(EMPTY);

  const refresh = useCallback(() => (user ? api('/api/cart').then(setCart) : Promise.resolve(setCart(EMPTY))), [user]);
  useEffect(() => { refresh().catch(() => {}); }, [refresh]);

  const add = (itemType, itemId, quantity = 1) => api('/api/cart/items', { method: 'POST', body: { itemType, itemId, quantity } }).then(setCart);
  const setQty = (id, quantity) => api(`/api/cart/items/${id}`, { method: 'PATCH', body: { quantity } }).then(setCart);
  const count = cart.lines.reduce((n, l) => n + l.quantity, 0);

  return <CartCtx.Provider value={{ cart, count, add, setQty, refresh }}>{children}</CartCtx.Provider>;
}
