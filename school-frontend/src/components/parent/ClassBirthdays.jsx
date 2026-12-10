import React, { useEffect, useState } from 'react';
import { Cake, PartyPopper } from 'lucide-react';
import { studentService } from '../../services/studentService';

const MONTHS = ['Jan', 'Feb', 'Mar', 'Apr', 'May', 'Jun', 'Jul', 'Aug', 'Sep', 'Oct', 'Nov', 'Dec'];
const when = (days) => (days === 0 ? 'Today' : days === 1 ? 'Tomorrow' : `In ${days} days`);

/**
 * Parent portal: a birthday wish when it is their own child's birthday, plus the upcoming
 * birthdays (next 7 days) of classmates in the same class and section -- name and day/month only.
 * Rendered only when the admin has the parent "Birthdays" module switched on.
 */
export const ClassBirthdays = ({ childName, reloadKey }) => {
  const [rows, setRows] = useState([]);
  const [loading, setLoading] = useState(true);

  useEffect(() => {
    let active = true;
    setLoading(true);
    studentService.getClassBirthdays()
      .then((res) => {
        if (active && res && res.success && Array.isArray(res.data)) setRows(res.data);
      })
      .catch(() => {})
      .finally(() => {
        if (active) setLoading(false);
      });
    return () => {
      active = false;
    };
  }, [reloadKey]);

  const ownToday = rows.find((r) => r.self && r.daysUntil === 0);

  return (
    <>
      {ownToday && (
        <div
          className="card"
          style={{
            marginBottom: '1.25rem',
            padding: '1rem 1.25rem',
            display: 'flex',
            alignItems: 'center',
            gap: '0.85rem',
            background: 'var(--primary-light)',
            border: '1px solid var(--primary-border)',
          }}
        >
          <PartyPopper size={28} color="var(--primary)" style={{ flexShrink: 0 }} />
          <div>
            <div style={{ fontSize: '1.05rem', fontWeight: 700, color: 'var(--text-main)' }}>
              Happy Birthday, {childName || ownToday.name}! 🎂
            </div>
            <div style={{ fontSize: '0.85rem', color: 'var(--text-muted)' }}>Wishing a wonderful year ahead from everyone at school.</div>
          </div>
        </div>
      )}

      <div className="card" style={{ marginBottom: '1.25rem' }}>
        <div className="card-header">
          <h3 className="card-title" style={{ display: 'flex', alignItems: 'center', gap: '0.45rem' }}>
            <Cake size={16} color="var(--primary)" />
            Class Birthdays
          </h3>
          <span className="badge badge-secondary">Next 7 days</span>
        </div>
        <div style={{ padding: '0.5rem 1.25rem 1rem' }}>
          {loading && <div style={{ color: 'var(--text-muted)', fontSize: '0.85rem', padding: '0.5rem 0' }}>Loading…</div>}
          {!loading && rows.length === 0 && (
            <div style={{ color: 'var(--text-muted)', fontSize: '0.85rem', padding: '0.5rem 0' }}>No birthdays in the class this week.</div>
          )}
          {!loading && rows.map((r) => (
            <div
              key={r.id}
              style={{ display: 'flex', alignItems: 'center', gap: '0.75rem', padding: '0.55rem 0', borderBottom: '1px solid var(--border-subtle)' }}
            >
              <Cake size={15} color={r.daysUntil === 0 ? 'var(--primary)' : 'var(--text-muted)'} style={{ flexShrink: 0 }} />
              <div style={{ flex: 1, fontSize: '0.875rem', fontWeight: r.self ? 700 : 500, color: 'var(--text-main)' }}>
                {r.name}{r.self ? ' (your child)' : ''}
              </div>
              <div style={{ fontSize: '0.8rem', color: 'var(--text-muted)' }}>{r.day} {MONTHS.at(r.month - 1)}</div>
              <span className={`badge ${r.daysUntil === 0 ? 'badge-success' : 'badge-secondary'}`}>{when(r.daysUntil)}</span>
            </div>
          ))}
        </div>
      </div>
    </>
  );
};
