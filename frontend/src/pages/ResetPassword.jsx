import { useState } from 'react';
import { Link, useNavigate, useSearchParams } from 'react-router-dom';
import { api } from '../api.js';

export default function ResetPassword() {
  const token = useSearchParams()[0].get('token') || '';
  const nav = useNavigate();
  const [password, setPassword] = useState('');
  const [err, setErr] = useState('');
  const [done, setDone] = useState(false);
  const submit = async (e) => {
    e.preventDefault(); setErr('');
    try { await api('/api/auth/reset-password', { method: 'POST', body: { token, newPassword: password } }); setDone(true); setTimeout(() => nav('/login'), 2500); }
    catch (x) { setErr(x.message); }
  };
  return (
    <form className="panel narrow" onSubmit={submit}>
      <h2>Choose a new password</h2>
      {done ? <p className="notice">Password changed. Taking you to sign in…</p> : (
        <>
          <label>New password<input type="password" required minLength={8} value={password} onChange={(e) => setPassword(e.target.value)} autoComplete="new-password" /></label>
          <p className="muted small">At least 8 characters.</p>
          {err && <p className="error">{err} <Link to="/forgot">Request a new link</Link></p>}
          <button className="btn wide" disabled={!token}>Change password</button>
        </>
      )}
    </form>
  );
}
