import { Component } from 'react';

/** Shows a readable message instead of a blank page if something in the UI crashes. */
export default class ErrorBoundary extends Component {
  state = { error: null };
  static getDerivedStateFromError(error) { return { error }; }
  componentDidCatch(error, info) { console.error('UI crashed:', error, info?.componentStack); }
  render() {
    if (!this.state.error) return this.props.children;
    return (
      <div className="panel narrow" role="alert">
        <h2>Something went wrong</h2>
        <p className="muted">Please refresh the page. If it keeps happening, tell us what you were doing.</p>
        <pre className="addr">{String(this.state.error?.message || this.state.error)}</pre>
        <button className="btn" onClick={() => window.location.reload()}>Refresh</button>
      </div>
    );
  }
}
