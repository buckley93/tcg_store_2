import { useState } from 'react';
import { Link, useLocation, useNavigate } from 'react-router-dom';
import { useAuth } from '../auth.jsx';

export default function Auth() {
  const { login, register } = useAuth();
  const nav = useNavigate();
  const from = useLocation().state?.from || '/';
  const [mode, setMode] = useState('login');
  const [f, setF] = useState({ email: '', password: '', firstName: '', lastName: '', acceptedTerms: false });
  const [err, setErr] = useState('');
  const [busy, setBusy] = useState(false);
  const set = (k) => (e) => setF({ ...f, [k]: e.target.value });

  const submit = async (e) => {
    e.preventDefault(); setBusy(true); setErr('');
    try {
      if (mode === 'login') await login(f.email, f.password); else await register(f);
      nav(from, { replace: true });
    } catch (x) { setErr(x.message); } finally { setBusy(false); }
  };

  return (
    <form className="panel narrow" onSubmit={submit}>
      <h2>{mode === 'login' ? 'Sign in' : 'Create your account'}</h2>
      {mode === 'register' && (
        <div className="row">
          <label>First name<input value={f.firstName} onChange={set('firstName')} autoComplete="given-name" /></label>
          <label>Last name<input value={f.lastName} onChange={set('lastName')} autoComplete="family-name" /></label>
        </div>
      )}
      <label>Email<input type="email" required value={f.email} onChange={set('email')} autoComplete="email" /></label>
      <label>Password<input type="password" required minLength={8} value={f.password} onChange={set('password')} autoComplete={mode === 'login' ? 'current-password' : 'new-password'} /></label>
      {mode === 'register' && <p className="muted small">At least 8 characters.</p>}
      {mode === 'register' && (
        <label className="check"><input type="checkbox" required checked={f.acceptedTerms} onChange={(e) => setF({ ...f, acceptedTerms: e.target.checked })} />
          <span>I agree to the <Link to="/terms" target="_blank">Terms of Sale</Link> and <Link to="/privacy" target="_blank">Privacy Policy</Link></span></label>
      )}
      {err && <p className="error">{err}</p>}
      <button className="btn wide" disabled={busy}>{mode === 'login' ? 'Sign in' : 'Create account'}</button>
      {mode === 'login' && <Link className="link small" to="/forgot">Forgot your password?</Link>}
      <button type="button" className="link" onClick={() => setMode(mode === 'login' ? 'register' : 'login')}>
        {mode === 'login' ? 'New here? Create an account' : 'Already have an account? Sign in'}
      </button>
    </form>
  );
}
