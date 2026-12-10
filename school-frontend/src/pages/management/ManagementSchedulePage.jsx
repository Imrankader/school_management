import React, { useEffect, useState } from 'react';
import { ScheduleUpdates } from '../../components/schedule/ScheduleUpdates';
import { managementPortalService } from '../../services/managementPortalService';

const today = () => new Date().toISOString().slice(0, 10);

// Read-only Daily Schedule page (business-modules plan, Task 4): every class's schedule for one
// date, grouped by class, mirroring the Admin Daily Schedule page's columns.
export const ManagementSchedulePage = () => {
  const [date, setDate] = useState(today());
  const [rows, setRows] = useState([]);
  const [loading, setLoading] = useState(true);

  useEffect(() => {
    let active = true;
    setLoading(true);
    managementPortalService.getSchedule({ date })
      .then((res) => {
        if (active && res.success && res.data) setRows(res.data);
      })
      .catch(() => {})
      .finally(() => {
        if (active) setLoading(false);
      });
    return () => {
      active = false;
    };
  }, [date]);

  const grouped = rows.reduce((acc, entry) => {
    const key = `${entry.className || ''} ${entry.section || ''}`.trim();
    (acc[key] = acc[key] || []).push(entry);
    return acc;
  }, {});

  return (
    <div>
      <section style={{ marginBottom: '1.5rem' }}>
        <h1 style={{ fontSize: '1.25rem', fontWeight: 700, color: 'var(--text-main)' }}>Daily Schedule</h1>
      </section>

      <div className="form-group" style={{ marginBottom: '1rem', maxWidth: '220px' }}>
        <label className="form-label">Date</label>
        <input type="date" className="form-input" value={date} onChange={(e) => setDate(e.target.value)} />
      </div>

      {!loading && Object.keys(grouped).length === 0 && (
        <div className="table-container">
          <div className="empty-state">
            <div className="empty-state-title">No schedule entries for this date</div>
          </div>
        </div>
      )}

      {Object.entries(grouped).map(([classKey, entries]) => (
        <div key={classKey} className="table-container" style={{ marginBottom: '1rem' }}>
          <div style={{ padding: '0.75rem 1rem', fontWeight: 650, fontSize: '0.875rem', borderBottom: '1px solid var(--border-subtle)' }}>
            {classKey}
          </div>
          <div className="table-responsive">
            <table className="table">
              <thead>
                <tr><th>Block</th><th>Session</th><th>Subject</th><th>Teacher</th></tr>
              </thead>
              <tbody>
                {entries.map((e) => (
                  <tr key={e.id}>
                    <td>{e.block}</td>
                    <td>{e.sessionName}</td>
                    <td>{e.subjectName}</td>
                    <td>{e.teacherName || '-'}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </div>
      ))}
      <ScheduleUpdates load={() => managementPortalService.getScheduleUpdates()} reloadKey="mgmt" />
    </div>
  );
};
