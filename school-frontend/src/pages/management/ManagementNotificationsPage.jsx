import React, { useEffect, useState } from 'react';
import { managementPortalService } from '../../services/managementPortalService';

// Read-only Notifications page (business-modules plan, Task 8): a feed, newest first, following
// whatever ordering getAllNotifications already returns.
export const ManagementNotificationsPage = () => {
  const [rows, setRows] = useState([]);
  const [loading, setLoading] = useState(true);

  useEffect(() => {
    managementPortalService.getNotifications()
      .then((res) => {
        if (res.success && res.data) setRows(res.data);
      })
      .catch(() => {})
      .finally(() => setLoading(false));
  }, []);

  return (
    <div>
      <section style={{ marginBottom: '1.5rem' }}>
        <h1 style={{ fontSize: '1.25rem', fontWeight: 700, color: 'var(--text-main)' }}>Notifications</h1>
      </section>

      {!loading && rows.length === 0 && (
        <div className="table-container">
          <div className="empty-state">
            <div className="empty-state-title">No notifications</div>
          </div>
        </div>
      )}

      <ul style={{ listStyle: 'none', padding: 0, margin: 0, display: 'flex', flexDirection: 'column', gap: '0.5rem' }}>
        {rows.map((n) => (
          <li
            key={n.id}
            style={{
              padding: '0.75rem 1rem',
              borderRadius: 'var(--radius-xs)',
              background: '#ffffff',
              border: '1px solid rgba(12, 20, 48, 0.05)',
            }}
          >
            <div style={{ display: 'flex', justifyContent: 'space-between', marginBottom: '0.35rem' }}>
              <span className="badge badge-secondary">{n.audience}</span>
              <span style={{ fontSize: '0.75rem', color: 'var(--text-muted)' }}>{n.date}</span>
            </div>
            <div style={{ fontSize: '0.875rem', color: 'var(--text-main)' }}>{n.message}</div>
          </li>
        ))}
      </ul>
    </div>
  );
};
