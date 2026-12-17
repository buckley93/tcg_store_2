import { useEffect, useState } from 'react';
import { Link, useSearchParams } from 'react-router-dom';
import { api, hasToken } from '../api.js';
import { useAuth } from '../auth.jsx';

export default function VerifyEmail() {
  const token = useSearchParams()[0].get('token') || '';
  const { refreshUser } = useAuth();
  const [state, setState] = useState('working');
  const [err, setErr] = useState('');

  useEffect(() => {
    api('/api/auth/verify-email', { method: 'POST', body: { token } })
      .then(() => { setState('ok'); if (hasToken()) refreshUser().catch(() => {}); })
      .catch((e) => { setErr(e.message); setState('bad'); });
  }, []); // eslint-disable-line react-hooks/exhaustive-deps

  return (
    <div className="panel narrow">
      <h2>Email confirmation</h2>
      {state === 'working' && <p className="muted">Confirming…</p>}
      {state === 'ok' && <><p className="notice">Your email is confirmed. You can check out now.</p><Link className="btn" to="/">Start shopping</Link></>}
      {state === 'bad' && <p className="error">{err} Sign in and use "Resend" in the banner at the top to get a fresh link.</p>}
    </div>
  );
}
