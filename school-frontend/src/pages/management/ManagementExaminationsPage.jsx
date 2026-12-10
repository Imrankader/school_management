import React, { useEffect, useMemo, useState } from 'react';
import { managementPortalService } from '../../services/managementPortalService';
import { CLASS_CONFIG, toDisplayClassName } from '../../utils/academicClassOrder';

const same = (a, b) => (a || '').trim().toLowerCase() === (b || '').trim().toLowerCase();
const byText = (a, b) => a.localeCompare(b, undefined, { numeric: true, sensitivity: 'base' });

// Read-only Examinations page (business-modules plan, Task 6): exam list, with a drill-down
// into one exam's marks by class/section/subject.
export const ManagementExaminationsPage = () => {
  const [exams, setExams] = useState([]);
  const [filters, setFilters] = useState({ className: '', section: '', examName: '', subjectName: '', search: '' });
  const [allMarks, setAllMarks] = useState([]);
  const [loading, setLoading] = useState(true);

  useEffect(() => {
    managementPortalService.getExams()
      .then((res) => {
        if (res.success && res.data) setExams(res.data);
      })
      .catch(() => {});
  }, []);

  // Every mark of the school is loaded once; the filters below work on it in the browser,
  // which also lets the Section and Subject dropdowns offer only values that have marks.
  useEffect(() => {
    managementPortalService.getExamMarks({})
      .then((res) => {
        if (res.success && res.data) setAllMarks(res.data);
      })
      .catch(() => {})
      .finally(() => setLoading(false));
  }, []);

  const inClass = (m) => !filters.className || same(m.className, filters.className);

  const sectionOptions = useMemo(() => {
    if (!filters.className) return [];
    return [...new Set(allMarks.filter(inClass).map((m) => (m.section || '').trim()).filter(Boolean))].sort(byText);
  }, [allMarks, filters.className]);

  const subjectOptions = useMemo(
    () => [...new Set(allMarks.map((m) => (m.subjectName || '').trim()).filter(Boolean))].sort(byText),
    [allMarks],
  );

  const marks = useMemo(() => {
    const q = filters.search.trim().toLowerCase();
    return allMarks.filter((m) => inClass(m)
      && (!filters.section || same(m.section, filters.section))
      && (!filters.examName || same(m.examName, filters.examName))
      && (!filters.subjectName || same(m.subjectName, filters.subjectName))
      && (!q || (m.studentName || '').toLowerCase().includes(q) || (m.admissionNumber || '').toLowerCase().includes(q)));
  }, [allMarks, filters]);

  const handleChange = (field) => (e) => setFilters((f) => ({
    ...f,
    [field]: e.target.value,
    ...(field === 'className' ? { section: '' } : {}),
  }));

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
          <select className="form-select" value={filters.className} onChange={handleChange('className')}>
            <option value="">All Classes</option>
            {CLASS_CONFIG.map((c) => (
              <option key={c.internalValue} value={c.internalValue}>{c.displayLabel}</option>
            ))}
          </select>
        </div>
        <div className="form-group" style={{ marginBottom: 0, minWidth: '130px' }}>
          <label className="form-label">Section</label>
          <select className="form-select" value={filters.section} onChange={handleChange('section')} disabled={!filters.className}>
            <option value="">All Sections</option>
            {sectionOptions.map((sec) => (
              <option key={sec} value={sec}>Section {sec}</option>
            ))}
          </select>
        </div>
        <div className="form-group" style={{ marginBottom: 0, minWidth: '160px' }}>
          <label className="form-label">Exam</label>
          <select className="form-select" value={filters.examName} onChange={handleChange('examName')}>
            <option value="">All Exams</option>
            {exams.map((ex) => (
              <option key={ex.id} value={ex.name}>{ex.name}</option>
            ))}
          </select>
        </div>
        <div className="form-group" style={{ marginBottom: 0, minWidth: '160px' }}>
          <label className="form-label">Subject</label>
          <select className="form-select" value={filters.subjectName} onChange={handleChange('subjectName')}>
            <option value="">All Subjects</option>
            {subjectOptions.map((sub) => (
              <option key={sub} value={sub}>{sub}</option>
            ))}
          </select>
        </div>
        <div className="form-group" style={{ marginBottom: 0, minWidth: '200px' }}>
          <label className="form-label">Search Student</label>
          <input className="form-input" value={filters.search} onChange={handleChange('search')} placeholder="Name or Adm No..." />
        </div>
      </div>
      <div className="table-container">
        <div className="table-responsive">
          <table className="table">
            <thead>
              <tr><th>Student</th><th>Class</th><th>Exam</th><th>Subject</th><th>Marks</th><th>Grade</th></tr>
            </thead>
            <tbody>
              {!loading && marks.map((m) => (
                <tr key={m.id}>
                  <td>{m.studentName}</td>
                  <td>{toDisplayClassName(m.className)} {m.section}</td>
                  <td>{m.examName}</td>
                  <td>{m.subjectName}</td>
                  <td>{m.marksObtained} / {m.maxMarks}</td>
                  <td>{m.grade}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
        {!loading && marks.length === 0 && <div className="empty-state"><div className="empty-state-title">No marks found</div></div>}
      </div>
    </div>
  );
};
