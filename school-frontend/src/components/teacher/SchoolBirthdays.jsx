import React, { useEffect, useState } from 'react';
import { Cake } from 'lucide-react';
import { studentService } from '../../services/studentService';
import { authService } from '../../services/authService';
import { toDisplayClassName } from '../../utils/academicClassOrder';

const MONTHS = ['Jan', 'Feb', 'Mar', 'Apr', 'May', 'Jun', 'Jul', 'Aug', 'Sep', 'Oct', 'Nov', 'Dec'];
const when = (days) => (days === 0 ? 'Today' : days === 1 ? 'Tomorrow' : `In ${days} days`);

/**
 * Teacher portal: upcoming student and staff birthdays (next 7 days) across the school -- name, class or
 * role, and day/month only. Rendered only when the admin has the teacher "Birthdays" module switched on.
 */
export const SchoolBirthdays = () => {
  const [rows, setRows] = useState([]);
  const [loading, setLoading] = useState(true);

  useEffect(() => {
    let active = true;
    const listOf = (r) => (r.status === 'fulfilled' && r.value && r.value.success && Array.isArray(r.value.data) ? r.value.data : []);
    Promise.allSettled([studentService.getSchoolBirthdays(), authService.getStaffBirthdays()])
      .then(([students, staff]) => {
        if (!active) return;
        const all = [
          ...listOf(students).map((r) => ({ ...r, key: `s-${r.id}`, kind: 'Student' })),
          ...listOf(staff).map((r) => ({ ...r, key: `t-${r.id}`, kind: r.role === 'ADMIN' ? 'Admin' : 'Teacher' })),
        ].sort((a, b) => a.daysUntil - b.daysUntil || (a.name || '').localeCompare(b.name || ''));
        setRows(all);
      })
      .finally(() => { if (active) setLoading(false); });
    return () => { active = false; };
  }, []);

  return (
    <div className="card" style={{ marginBottom: '1.25rem' }}>
      <div className="card-header">
        <h3 className="card-title" style={{ display: 'flex', alignItems: 'center', gap: '0.45rem' }}>
          <Cake size={16} color="var(--primary)" />
          Birthdays
        </h3>
        <span className="badge badge-secondary">Next 7 days</span>
      </div>
      <div style={{ padding: '0.5rem 1.25rem 1rem' }}>
        {loading && <div style={{ color: 'var(--text-muted)', fontSize: '0.85rem', padding: '0.5rem 0' }}>Loading…</div>}
        {!loading && rows.length === 0 && (
          <div style={{ color: 'var(--text-muted)', fontSize: '0.85rem', padding: '0.5rem 0' }}>No birthdays this week.</div>
        )}
        {!loading && rows.map((r) => (
          <div key={r.key} style={{ display: 'flex', alignItems: 'center', gap: '0.75rem', padding: '0.55rem 0', borderBottom: '1px solid var(--border-subtle)' }}>
            <Cake size={15} color={r.daysUntil === 0 ? 'var(--primary)' : 'var(--text-muted)'} style={{ flexShrink: 0 }} />
            <div style={{ flex: 1, fontSize: '0.875rem', fontWeight: 500, color: 'var(--text-main)' }}>
              {r.name}
              <span style={{ color: 'var(--text-muted)', fontWeight: 400 }}>
                {r.kind === 'Student'
                  ? (r.className ? ` · ${toDisplayClassName(r.className)}${r.section ? ` ${r.section}` : ''}` : '')
                  : ` · ${r.kind}`}
              </span>
            </div>
            <div style={{ fontSize: '0.8rem', color: 'var(--text-muted)' }}>{r.day} {MONTHS.at(r.month - 1)}</div>
            <span className={`badge ${r.daysUntil === 0 ? 'badge-success' : 'badge-secondary'}`}>{when(r.daysUntil)}</span>
          </div>
        ))}
      </div>
    </div>
  );
};
