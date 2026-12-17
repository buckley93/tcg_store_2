import { Link } from 'react-router-dom';
import { useCart } from '../cart.jsx';
import { money } from '../api.js';

export default function Cart() {
  const { cart, setQty } = useCart();
  if (cart.lines.length === 0) return <div className="panel narrow"><h2>Your cart is empty</h2><p className="muted">Items you add are saved to your account, so they will be here on any device.</p><Link className="btn" to="/">Browse the shop</Link></div>;
  return (
    <div className="panel">
      <h2>Your cart</h2>
      <ul className="lines">
        {cart.lines.map((l) => (
          <li key={l.id}>
            {l.imageUrl && <img src={l.imageUrl} alt="" />}
            <div className="grow"><strong>{l.description}</strong><p className="muted small">{money(l.unitPrice)} each</p></div>
            {l.itemType === 'GRADED' ? <span className="muted small">1 of 1</span> : (
              <div className="stepper">
                <button aria-label="Decrease" onClick={() => setQty(l.id, l.quantity - 1)}>−</button>
                <span>{l.quantity}</span>
                <button aria-label="Increase" disabled={l.quantity >= l.available} onClick={() => setQty(l.id, l.quantity + 1)}>+</button>
              </div>
            )}
            <strong className="price">{money(l.lineTotal)}</strong>
            <button className="link" onClick={() => setQty(l.id, 0)}>Remove</button>
          </li>
        ))}
      </ul>
      <dl className="totals"><dt>Subtotal</dt><dd>{money(cart.subtotal)}</dd><dt>Shipping and tax</dt><dd className="muted small">Calculated at checkout</dd></dl>
      <Link className="btn wide" to="/checkout">Checkout</Link>
    </div>
  );
}
