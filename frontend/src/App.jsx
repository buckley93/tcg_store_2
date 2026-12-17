import { useState } from 'react';
import { Link, Navigate, Route, Routes, useLocation } from 'react-router-dom';
import { api } from './api.js';
import { useAuth } from './auth.jsx';
import Header from './components/Header.jsx';
import Shop from './pages/Shop.jsx';
import Auth from './pages/Auth.jsx';
import Cart from './pages/Cart.jsx';
import Checkout from './pages/Checkout.jsx';
import Orders from './pages/Orders.jsx';
import Account from './pages/Account.jsx';
import Admin from './pages/Admin.jsx';
import ForgotPassword from './pages/ForgotPassword.jsx';
import ResetPassword from './pages/ResetPassword.jsx';
import VerifyEmail from './pages/VerifyEmail.jsx';
import { Privacy, Terms, Returns } from './pages/Legal.jsx';

function Guard({ admin, children }) {
  const { user, ready } = useAuth();
  const loc = useLocation();
  if (!ready) return <p className="muted pad">Loading…</p>;
  if (!user) return <Navigate to="/login" state={{ from: loc.pathname }} replace />;
  if (admin && user.role !== 'ADMIN') return <Navigate to="/" replace />;
  return children;
}

function VerifyBanner() {
  const { user } = useAuth();
  const [msg, setMsg] = useState('');
  if (!user || user.emailVerified) return null;
  const resend = () => api('/api/me/resend-verification', { method: 'POST' }).then(() => setMsg('Sent. Check your inbox.')).catch((e) => setMsg(e.message));
  return <div className="banner">Please confirm your email address to check out. {msg || <button className="link" onClick={resend}>Resend the email</button>}</div>;
}

export default function App() {
  return (
    <>
      <Header />
      <VerifyBanner />
      <main className="page">
        <Routes>
          <Route path="/" element={<Shop />} />
          <Route path="/login" element={<Auth />} />
          <Route path="/forgot" element={<ForgotPassword />} />
          <Route path="/reset" element={<ResetPassword />} />
          <Route path="/verify" element={<VerifyEmail />} />
          <Route path="/privacy" element={<Privacy />} />
          <Route path="/terms" element={<Terms />} />
          <Route path="/returns" element={<Returns />} />
          <Route path="/cart" element={<Guard><Cart /></Guard>} />
          <Route path="/checkout" element={<Guard><Checkout /></Guard>} />
          <Route path="/orders" element={<Guard><Orders /></Guard>} />
          <Route path="/account" element={<Guard><Account /></Guard>} />
          <Route path="/admin" element={<Guard admin><Admin /></Guard>} />
          <Route path="*" element={<Navigate to="/" replace />} />
        </Routes>
      </main>
      <footer className="footer"><Link to="/terms">Terms of Sale</Link><Link to="/privacy">Privacy</Link><Link to="/returns">Returns</Link></footer>
    </>
  );
}
