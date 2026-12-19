import React, { useEffect, useState } from 'react';
import { Bell } from 'lucide-react';

const TAG = '[Schedule]';
const clean = (message) => {
  const m = (message || '').trim();
  return m.startsWith(TAG) ? m.slice(TAG.length).trim() : m;
};

/**
 * Daily Schedule alerts (a session scheduled, updated or cancelled). These are shown only inside
 * the Daily Schedule module; the Notifications module no longer lists them.
 * `load` is a function returning the API response ({ success, data: NotificationDTO[] }).
 */
export const ScheduleUpdates = ({ load, reloadKey, limit = 20 }) => {
  const [items, setItems] = useState([]);
  const [loading, setLoading] = useState(true);

  useEffect(() => {
    let active = true;
    setLoading(true);
    Promise.resolve()
      .then(load)
      .then((res) => {
        if (active && res && res.success && Array.isArray(res.data)) setItems(res.data);
      })
      .catch(() => {})
      .finally(() => {
        if (active) setLoading(false);
      });
    return () => {
      active = false;
    };
  }, [reloadKey]);

  // One schedule change is sent to the class AND to the staff, so the admin/management history holds it twice
  // with identical text: list it once (same day + same wording).
  const unique = items.filter((n, i) => items.findIndex((m) => m.date === n.date && clean(m.message) === clean(n.message)) === i);
  const shown = unique.slice(0, limit);

  return (
    <div className="card" style={{ marginTop: '1.25rem' }}>
      <div className="card-header">
        <h3 className="card-title" style={{ display: 'flex', alignItems: 'center', gap: '0.45rem' }}>
          <Bell size={15} color="var(--primary)" />
          Schedule Updates
        </h3>
        {!loading && <span className="badge badge-secondary">{unique.length}</span>}
      </div>
      <div style={{ padding: '0.5rem 1.25rem 1rem' }}>
        {loading && <div style={{ color: 'var(--text-muted)', fontSize: '0.85rem', padding: '0.5rem 0' }}>Loading…</div>}
        {!loading && shown.length === 0 && (
          <div style={{ color: 'var(--text-muted)', fontSize: '0.85rem', padding: '0.5rem 0' }}>No schedule updates yet.</div>
        )}
        {!loading && shown.map((n) => (
          <div key={n.id} style={{ display: 'flex', gap: '0.75rem', padding: '0.6rem 0', borderBottom: '1px solid var(--border-subtle)' }}>
            <div style={{ minWidth: '88px', fontSize: '0.78rem', color: 'var(--text-muted)' }}>{n.date}</div>
            <div style={{ fontSize: '0.875rem', color: 'var(--text-main)' }}>{clean(n.message)}</div>
          </div>
        ))}
      </div>
    </div>
  );
};
