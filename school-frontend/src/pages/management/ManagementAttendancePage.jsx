import React, { useEffect, useState } from 'react';
import { managementPortalService } from '../../services/managementPortalService';
import { toDisplayClassName } from '../../utils/academicClassOrder';

const today = () => new Date().toISOString().slice(0, 10);

// Read-only Attendance page (business-modules plan, Task 3): daily attendance plus a leave
// table (student + staff), both under the single MGMT_ATTENDANCE permission.
export const ManagementAttendancePage = () => {
  const [date, setDate] = useState(today());
  const [personType, setPersonType] = useState('ALL');
  const [attendance, setAttendance] = useState(null);
  const [loading, setLoading] = useState(true);
  const [leave, setLeave] = useState(null);

  useEffect(() => {
    let active = true;
    setLoading(true);
    managementPortalService.getAttendance({ date, personType })
      .then((res) => {
        if (active && res.success && res.data) setAttendance(res.data);
      })
      .catch(() => {})
      .finally(() => {
        if (active) setLoading(false);
      });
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

  const absentees = attendance?.absentees || [];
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
            <option value="ALL">All</option>
            <option value="STUDENT">Student</option>
            <option value="TEACHER">Teacher</option>
          </select>
        </div>
      </div>

      <h2 style={{ fontSize: '1rem', fontWeight: 650, color: 'var(--text-main)', marginBottom: '0.75rem' }}>
        Absent on {date}{!loading && ` (${absentees.length})`}
      </h2>
      <div className="table-container" style={{ marginBottom: '1.5rem' }}>
        <div className="table-responsive">
          <table className="table">
            <thead>
              <tr><th>Name</th><th>Type</th><th>Admission No.</th><th>Class</th><th>Section</th><th>Reason</th></tr>
            </thead>
            <tbody>
              {!loading && absentees.map((a) => (
                <tr key={`${a.personType}-${a.personId}`}>
                  <td>{a.name}</td>
                  <td>{a.personType === 'STUDENT' ? 'Student' : 'Teacher'}</td>
                  <td>{a.admissionNumber || '-'}</td>
                  <td>{a.className ? toDisplayClassName(a.className) : '-'}</td>
                  <td>{a.section || '-'}</td>
                  <td>{a.onLeave ? `On leave${a.reason ? ': ' + a.reason : ''}` : 'Marked absent'}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
        {!loading && absentees.length === 0 && <div className="empty-state"><div className="empty-state-title">No one was marked absent on this date</div></div>}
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
                  <td>{toDisplayClassName(l.className)} {l.section}</td>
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
