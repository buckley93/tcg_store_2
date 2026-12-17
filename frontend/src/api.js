// Thin fetch wrapper. VITE_API_URL is empty on the web (same origin) and absolute in the mobile build.
const BASE = import.meta.env.VITE_API_URL || '';

let token = localStorage.getItem('token');
export function setToken(t) {
  token = t;
  if (t) localStorage.setItem('token', t); else localStorage.removeItem('token');
}
export const hasToken = () => !!token;

export async function api(path, { method = 'GET', body } = {}) {
  const res = await fetch(BASE + path, {
    method,
    headers: { 'Content-Type': 'application/json', ...(token ? { Authorization: `Bearer ${token}` } : {}) },
    body: body ? JSON.stringify(body) : undefined,
  });
  if (res.status === 204) return null;
  const text = await res.text();
  const data = text ? JSON.parse(text) : null;
  if (!res.ok) {
    if (res.status === 401 && token) { setToken(null); }
    throw new Error(data?.error || (res.status === 401 ? 'Please sign in again' : 'Something went wrong'));
  }
  return data;
}

export const money = (n) => new Intl.NumberFormat('en-US', { style: 'currency', currency: 'USD' }).format(n ?? 0);
