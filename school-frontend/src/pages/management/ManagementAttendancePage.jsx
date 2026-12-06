import React, { useEffect, useState } from 'react';
import { managementPortalService } from '../../services/managementPortalService';

const today = () => new Date().toISOString().slice(0, 10);

// Read-only Attendance page (business-modules plan, Task 3): daily attendance plus a leave
// table (student + staff), both under the single MGMT_ATTENDANCE permission.
export const ManagementAttendancePage = () => {
  const [date, setDate] = useState(today());
  const [personType, setPersonType] = useState('STUDENT');
  const [attendance, setAttendance] = useState(null);
  const [leave, setLeave] = useState(null);

  useEffect(() => {
    let active = true;
    managementPortalService.getAttendance({ date, personType })
      .then((res) => {
        if (active && res.success && res.data) setAttendance(res.data);
      })
      .catch(() => {});
    return () => {
      active = false;
    };
  }, [date, personType]);

  useEffect(() => {
    let active = true;
    managementPortalService.getLeave()
      .then((res) => {
        if (active && res.success && res.data) setLeave(res.data);
      })
      .catch(() => {});
    return () => {
      active = false;
    };
  }, []);

  const records = attendance?.records || [];
  const studentLeave = leave?.studentLeave || [];
  const staffLeave = leave?.staffLeave || [];

  return (
    <div>
      <section style={{ marginBottom: '1.5rem' }}>
        <h1 style={{ fontSize: '1.25rem', fontWeight: 700, color: 'var(--text-main)' }}>Attendance</h1>
      </section>

      <div style={{ display: 'flex', gap: '0.75rem', marginBottom: '1rem', flexWrap: 'wrap' }}>
        <div className="form-group" style={{ marginBottom: 0 }}>
          <label className="form-label">Date</label>
          <input type="date" className="form-input" value={date} onChange={(e) => setDate(e.target.value)} />
        </div>
        <div className="form-group" style={{ marginBottom: 0, minWidth: '140px' }}>
          <label className="form-label">Person Type</label>
          <select className="form-select" value={personType} onChange={(e) => setPersonType(e.target.value)}>
            <option value="STUDENT">Student</option>
            <option value="TEACHER">Teacher</option>
            <option value="WORKER">Worker</option>
          </select>
        </div>
      </div>

      <div className="stat-grid" style={{ marginBottom: '1.5rem' }}>
        <div className="stat-card">
          <div>
            <div className="stat-label">Present</div>
            <div className="stat-value">{attendance?.present ?? 0}</div>
          </div>
        </div>
        <div className="stat-card">
          <div>
            <div className="stat-label">Absent</div>
            <div className="stat-value">{attendance?.absent ?? 0}</div>
          </div>
        </div>
      </div>

      <div className="table-container" style={{ marginBottom: '1.5rem' }}>
        <div className="table-responsive">
          <table className="table">
            <thead>
              <tr><th>Person ID</th><th>Date</th><th>Status</th></tr>
            </thead>
            <tbody>
              {records.map((r) => (
                <tr key={r.id}><td>{r.personId}</td><td>{r.date}</td><td>{r.status}</td></tr>
              ))}
            </tbody>
          </table>
        </div>
        {records.length === 0 && <div className="empty-state"><div className="empty-state-title">No attendance records</div></div>}
      </div>

      <h2 style={{ fontSize: '1rem', fontWeight: 650, color: 'var(--text-main)', marginBottom: '0.75rem' }}>Student Leave</h2>
      <div className="table-container" style={{ marginBottom: '1.5rem' }}>
        <div className="table-responsive">
          <table className="table">
            <thead>
              <tr><th>Student</th><th>Class</th><th>Start</th><th>End</th><th>Reason</th></tr>
            </thead>
            <tbody>
              {studentLeave.map((l) => (
                <tr key={l.recordId || l.id}>
                  <td>{l.studentName}</td>
                  <td>{l.className} {l.section}</td>
                  <td>{l.startDate || l.leaveDate}</td>
                  <td>{l.endDate || l.leaveDate}</td>
                  <td>{l.reason}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
        {studentLeave.length === 0 && <div className="empty-state"><div className="empty-state-title">No student leave records</div></div>}
      </div>

      <h2 style={{ fontSize: '1rem', fontWeight: 650, color: 'var(--text-main)', marginBottom: '0.75rem' }}>Staff Leave</h2>
      <div className="table-container">
        <div className="table-responsive">
          <table className="table">
            <thead>
              <tr><th>Teacher</th><th>Start</th><th>End</th><th>Reason</th></tr>
            </thead>
            <tbody>
              {staffLeave.map((l) => (
                <tr key={l.id}>
                  <td>{l.teacherName}</td>
                  <td>{l.startDate}</td>
                  <td>{l.endDate}</td>
                  <td>{l.reason}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
        {staffLeave.length === 0 && <div className="empty-state"><div className="empty-state-title">No staff leave records</div></div>}
      </div>
    </div>
  );
};
