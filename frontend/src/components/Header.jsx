import { NavLink, Link } from 'react-router-dom';
import { useAuth } from '../auth.jsx';
import { useCart } from '../cart.jsx';

export default function Header() {
  const { user, logout } = useAuth();
  const { count } = useCart();
  return (
    <>
      <header className="topbar">
        <Link to="/" className="brand">Foil &amp; Sleeve</Link>
        <nav className="topnav">
          <NavLink to="/" end>Shop</NavLink>
          {user && <NavLink to="/orders">Orders</NavLink>}
          {user?.role === 'ADMIN' && <NavLink to="/admin">Admin</NavLink>}
          <NavLink to="/cart" className="cartlink">Cart{count > 0 && <b className="badge">{count}</b>}</NavLink>
          {user ? <button className="link" onClick={logout}>Sign out</button> : <NavLink to="/login">Sign in</NavLink>}
        </nav>
      </header>
      <nav className="tabbar" aria-label="Main">
        <NavLink to="/" end>Shop</NavLink>
        <NavLink to="/cart">Cart{count > 0 && <b className="badge">{count}</b>}</NavLink>
        <NavLink to="/orders">Orders</NavLink>
        <NavLink to={user ? '/account' : '/login'}>{user ? 'Account' : 'Sign in'}</NavLink>
        {user?.role === 'ADMIN' && <NavLink to="/admin">Admin</NavLink>}
      </nav>
    </>
  );
}
