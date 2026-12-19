import React from 'react';

/** Grey blocks while a page loads. */
export const PageSkeleton = ({ cards = 4 }) => (
  <div aria-busy="true" aria-label="Loading">
    <div className="stat-grid">
      {Array.from({ length: cards }).map((_, i) => (
        <div key={i} className="stat-card" style={{ minHeight: '5.5rem' }}>
          <div style={{ width: '100%' }}>
            <div className="skeleton" style={{ height: '0.8rem', width: '40%', marginBottom: '0.6rem' }} />
            <div className="skeleton" style={{ height: '1.6rem', width: '65%' }} />
          </div>
        </div>
      ))}
    </div>
    <div className="skeleton" style={{ height: '14rem', width: '100%' }} />
  </div>
);

/** A failed load: what went wrong, and a way to try again. */
export const PageError = ({ message, onRetry }) => (
  <div className="card" style={{ padding: '1.25rem', maxWidth: '36rem' }}>
    <h2 style={{ fontSize: '1rem', fontWeight: 700, marginBottom: '0.4rem', color: 'var(--text-main)' }}>This page could not load</h2>
    <p style={{ color: 'var(--text-muted)', fontSize: '0.875rem', marginBottom: '0.9rem' }}>{message}</p>
    <button type="button" className="btn btn-primary" onClick={onRetry}>Try again</button>
  </div>
);
