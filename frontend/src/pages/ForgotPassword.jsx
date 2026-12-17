import { useState } from 'react';
import { Link } from 'react-router-dom';
import { api } from '../api.js';

export default function ForgotPassword() {
  const [email, setEmail] = useState('');
  const [sent, setSent] = useState(false);
  const [err, setErr] = useState('');
  const submit = async (e) => {
    e.preventDefault(); setErr('');
    try { await api('/api/auth/forgot-password', { method: 'POST', body: { email } }); setSent(true); } catch (x) { setErr(x.message); }
  };
  return (
    <form className="panel narrow" onSubmit={submit}>
      <h2>Reset your password</h2>
      {sent ? <p className="notice">If that email has an account, a reset link is on its way. It's valid for one hour.</p> : (
        <>
          <p className="muted small">Enter your email and we'll send you a link to choose a new password.</p>
          <label>Email<input type="email" required value={email} onChange={(e) => setEmail(e.target.value)} autoComplete="email" /></label>
          {err && <p className="error">{err}</p>}
          <button className="btn wide">Send reset link</button>
        </>
      )}
      <Link className="link" to="/login">Back to sign in</Link>
    </form>
  );
}
