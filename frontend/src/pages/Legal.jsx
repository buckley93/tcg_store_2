import { Link } from 'react-router-dom';

/*
 * TEMPLATE TEXT. Replace every [BRACKETED] value with your details and have a lawyer review these three pages
 * before you launch. They describe what this application actually does; if you change the app, update the text.
 */
const BUSINESS = '[YOUR BUSINESS NAME]';
const CONTACT = '[YOUR SUPPORT EMAIL]';
const ADDRESS = '[YOUR BUSINESS ADDRESS]';
const UPDATED = '[DATE]';

function Page({ title, children }) {
  return (
    <article className="panel legal">
      <h1 style={{ fontSize: '1.8rem' }}>{title}</h1>
      <p className="muted small">Last updated {UPDATED}</p>
      {children}
      <p className="muted small">Questions? Email <a href={`mailto:${CONTACT}`}>{CONTACT}</a>. {BUSINESS}, {ADDRESS}.</p>
    </article>
  );
}

export function Privacy() {
  return (
    <Page title="Privacy Policy">
      <h3>What we collect</h3>
      <p>Your name, email address and password (stored only as a one-way hash), the shipping addresses you enter, your cart and your order history. Card numbers are entered into Stripe's secure fields and never reach our servers; we keep only Stripe's reference to your card, its brand, last four digits and expiry date if you choose to save it.</p>
      <h3>How we protect it</h3>
      <p>Saved addresses and the address on each order are encrypted in our database. Connections to the site use HTTPS. You can ask us to delete your account at any time.</p>
      <h3>Who we share it with</h3>
      <p>Only the services needed to run the store: Stripe (payments and sales tax calculation), EasyPost and the carrier you choose (shipping rates and labels, using your name and address), our email provider (order and account emails), and an error-tracking service that receives technical error details but not your personal information.</p>
      <h3>How long we keep it</h3>
      <p>Order records, including the shipping address, are kept for seven years to meet tax and accounting requirements, then deleted. Your account details are kept until you ask us to delete the account.</p>
      <h3>Your choices</h3>
      <p>You can view and change your saved address and cards in <Link to="/account">Account</Link>. To request a copy of your data or deletion of your account, email us. We do not sell your personal information and do not use advertising trackers.</p>
      <h3>Children</h3>
      <p>The store is not intended for people under 13, and we do not knowingly collect their information.</p>
    </Page>
  );
}

export function Terms() {
  return (
    <Page title="Terms of Sale">
      <h3>Orders and payment</h3>
      <p>An order is accepted when your payment is confirmed and you receive our confirmation email. Prices are in US dollars. We may cancel and refund an order if an item is out of stock or mispriced.</p>
      <h3>Condition and grading</h3>
      <p>Singles are sold by the condition shown (Near Mint, Lightly Played, Moderately Played or Damaged) as we assess it using common trading-card standards. Graded cards are sold as certified by the grading company shown (PSA, TAG or BGS); we do not grade cards ourselves, and a grader's grade is its opinion. Cert numbers are shown so you can verify them with the grader.</p>
      <h3>Shipping and tax</h3>
      <p>We ship within the United States. Shipping is quoted from live carrier rates at checkout. Sales tax is calculated from your delivery address and shown before you pay. Delivery times are carrier estimates, not guarantees. Risk of loss passes to you on delivery.</p>
      <h3>Returns and refunds</h3>
      <p>See our <Link to="/returns">Returns Policy</Link>.</p>
      <h3>Accounts</h3>
      <p>You are responsible for keeping your password safe. We may suspend accounts used for fraud or abuse.</p>
      <h3>Liability</h3>
      <p>To the extent the law allows, our liability for any order is limited to the amount you paid for it. Nothing here limits rights you have under law that cannot be waived.</p>
      <h3>Governing law</h3>
      <p>These terms are governed by the laws of the State of [YOUR STATE].</p>
    </Page>
  );
}

export function Returns() {
  return (
    <Page title="Returns Policy">
      <h3>Window</h3>
      <p>Tell us within [14] days of delivery. Use "Request a return" on the order in <Link to="/orders">Your orders</Link>, or email us.</p>
      <h3>What can be returned</h3>
      <p>Items that arrive damaged, are not the card, condition or grade we listed, or are the wrong item. Returned cards must come back in the same condition and in protective sleeves, with the original graded case intact for slabs. We may decline returns of items that are changed or damaged after delivery, or of items that were described accurately and simply not wanted.</p>
      <h3>How it works</h3>
      <p>We reply with instructions and a return address. We recommend insured, tracked shipping for anything valuable, because returns that are lost in transit cannot be refunded until we receive them.</p>
      <h3>Refunds</h3>
      <p>Approved refunds go to your original payment method and can take 5 to 10 business days to appear. We refund the item price and the sales tax on it. Original shipping is refunded if the return is our error. [Return shipping is paid by you unless the return is our error.]</p>
    </Page>
  );
}
