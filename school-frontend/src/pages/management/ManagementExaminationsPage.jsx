import React, { useEffect, useState } from 'react';
import { managementPortalService } from '../../services/managementPortalService';

// Read-only Examinations page (business-modules plan, Task 6): exam list, with a drill-down
// into one exam's marks by class/section/subject.
export const ManagementExaminationsPage = () => {
  const [exams, setExams] = useState([]);
  const [filters, setFilters] = useState({ className: '', section: '', examName: '', subjectName: '' });
  const [marks, setMarks] = useState([]);

  useEffect(() => {
    managementPortalService.getExams()
      .then((res) => {
        if (res.success && res.data) setExams(res.data);
      })
      .catch(() => {});
  }, []);

  useEffect(() => {
    let active = true;
    managementPortalService.getExamMarks(filters)
      .then((res) => {
        if (active && res.success && res.data) setMarks(res.data);
      })
      .catch(() => {});
    return () => {
      active = false;
    };
  }, [filters]);

  const handleChange = (field) => (e) => setFilters((f) => ({ ...f, [field]: e.target.value }));

  return (
    <div>
      <section style={{ marginBottom: '1.5rem' }}>
        <h1 style={{ fontSize: '1.25rem', fontWeight: 700, color: 'var(--text-main)' }}>Examinations</h1>
      </section>

      <h2 style={{ fontSize: '1rem', fontWeight: 650, color: 'var(--text-main)', marginBottom: '0.75rem' }}>Exams</h2>
      <div className="table-container" style={{ marginBottom: '1.5rem' }}>
        <div className="table-responsive">
          <table className="table">
            <thead>
              <tr><th>Name</th><th>Date</th><th>Total Marks</th></tr>
            </thead>
            <tbody>
              {exams.map((exam) => (
                <tr key={exam.id}><td>{exam.name}</td><td>{exam.examDate}</td><td>{exam.totalMarks}</td></tr>
              ))}
            </tbody>
          </table>
        </div>
        {exams.length === 0 && <div className="empty-state"><div className="empty-state-title">No exams found</div></div>}
      </div>

      <h2 style={{ fontSize: '1rem', fontWeight: 650, color: 'var(--text-main)', marginBottom: '0.75rem' }}>Marks</h2>
      <div style={{ display: 'flex', gap: '0.75rem', marginBottom: '1rem', flexWrap: 'wrap' }}>
        <div className="form-group" style={{ marginBottom: 0, minWidth: '140px' }}>
          <label className="form-label">Class</label>
          <input className="form-input" value={filters.className} onChange={handleChange('className')} />
        </div>
        <div className="form-group" style={{ marginBottom: 0, minWidth: '120px' }}>
          <label className="form-label">Section</label>
          <input className="form-input" value={filters.section} onChange={handleChange('section')} />
        </div>
        <div className="form-group" style={{ marginBottom: 0, minWidth: '160px' }}>
          <label className="form-label">Exam</label>
          <input className="form-input" value={filters.examName} onChange={handleChange('examName')} />
        </div>
        <div className="form-group" style={{ marginBottom: 0, minWidth: '160px' }}>
          <label className="form-label">Subject</label>
          <input className="form-input" value={filters.subjectName} onChange={handleChange('subjectName')} />
        </div>
      </div>
      <div className="table-container">
        <div className="table-responsive">
          <table className="table">
            <thead>
              <tr><th>Student</th><th>Class</th><th>Exam</th><th>Subject</th><th>Marks</th><th>Grade</th></tr>
            </thead>
            <tbody>
              {marks.map((m) => (
                <tr key={m.id}>
                  <td>{m.studentName}</td>
                  <td>{m.className} {m.section}</td>
                  <td>{m.examName}</td>
                  <td>{m.subjectName}</td>
                  <td>{m.marksObtained} / {m.maxMarks}</td>
                  <td>{m.grade}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
        {marks.length === 0 && <div className="empty-state"><div className="empty-state-title">No marks found</div></div>}
      </div>
    </div>
  );
};
