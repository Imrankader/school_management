import React, { useEffect, useState } from 'react';
import { managementPortalService } from '../../services/managementPortalService';

const FIELDS = {
  fromDate: { label: 'From', type: 'date' },
  toDate: { label: 'To', type: 'date' },
  className: { label: 'Class', type: 'text', placeholder: 'Class name' },
  section: { label: 'Section', type: 'text', placeholder: 'Section' },
  academicYear: { label: 'Academic Year', type: 'text', placeholder: 'e.g. 2025-26' },
  examName: { label: 'Exam', type: 'text', placeholder: 'Exam name' },
  paymentMethod: { label: 'Payment Method', type: 'text', placeholder: 'e.g. CASH' },
};

// Grouped by the REPORT_* permission that gates each section. Each report lists only the filters
// the backend can really apply to its data (see the reports ledger, Ruling 4): there is no
// academic-year filter on students/marks, nor a date filter on the fee-collection totals.
const REPORT_GROUPS = [
  {
    permission: 'REPORT_STUDENTS',
    title: 'Students',
    reports: [
      { type: 'STUDENT_DIRECTORY', label: 'Student Directory', filters: ['className', 'section'] },
      { type: 'CLASS_WISE_STUDENTS', label: 'Class-wise Student List', filters: ['className', 'section'] },
    ],
  },
  {
    permission: 'REPORT_STAFF',
    title: 'Staff',
    reports: [{ type: 'STAFF_DIRECTORY', label: 'Staff Directory', filters: [] }],
  },
  {
    permission: 'REPORT_ATTENDANCE',
    title: 'Attendance & Leave',
    reports: [
      { type: 'STUDENT_ATTENDANCE', label: 'Student Attendance', filters: ['fromDate', 'toDate', 'className', 'section'], note: 'Leave the dates blank for today.' },
      { type: 'STAFF_ATTENDANCE', label: 'Staff Attendance', filters: ['fromDate', 'toDate'], note: 'Leave the dates blank for today.' },
      { type: 'STUDENT_LEAVE', label: 'Student Leave', filters: ['fromDate', 'toDate', 'className'] },
      { type: 'STAFF_LEAVE', label: 'Staff Leave', filters: ['fromDate', 'toDate'] },
    ],
  },
  {
    permission: 'REPORT_FINANCE',
    title: 'Finance',
    reports: [
      { type: 'FEE_COLLECTION', label: 'Fee Collection', filters: ['className'], note: 'Current class-wise totals.' },
      { type: 'OUTSTANDING_FEES', label: 'Outstanding Fees', filters: ['className'] },
      { type: 'PAYMENT_HISTORY', label: 'Payment History', filters: ['fromDate', 'toDate', 'paymentMethod'] },
    ],
  },
  {
    permission: 'REPORT_EXAMINATIONS',
    title: 'Examinations',
    reports: [{ type: 'EXAMINATION_RESULTS', label: 'Examination Results', filters: ['className', 'section', 'examName'] }],
  },
  {
    permission: 'REPORT_BOARD_RESULTS',
    title: 'Board Results',
    reports: [{ type: 'BOARD_RESULTS', label: 'Board Results', filters: ['academicYear'] }],
  },
];

const failureMessage = (error) => {
  const status = error?.response?.status;
  if (status === 403) return 'You do not have permission to download this report.';
  if (status === 400) return 'The report could not be built with these filters. Please check them (for example, the date range).';
  return 'The report could not be downloaded. Please try again.';
};

// Report Centre (reports plan, Task 4): one card per permitted report, each with only the filters
// that apply to it and a PDF / Excel download pair. Whether sensitive columns appear is decided by
// the server from the account's SENSITIVE_DATA permission, not by anything on this page.
export const ManagementReportCentrePage = () => {
  const [permissions, setPermissions] = useState(null);
  const [filters, setFilters] = useState({});
  const [busy, setBusy] = useState(null);
  const [errors, setErrors] = useState({});

  useEffect(() => {
    let active = true;
    managementPortalService.getMe()
      .then((res) => {
        if (active) setPermissions(res.success && res.data ? res.data.permissions || {} : {});
      })
      .catch(() => {
        if (active) setPermissions({});
      });
    return () => {
      active = false;
    };
  }, []);

  const setFilter = (type, field, value) => {
    setFilters((prev) => ({ ...prev, [type]: { ...prev[type], [field]: value } }));
  };

  const download = async (type, format) => {
    setBusy(`${type}:${format}`);
    setErrors((prev) => ({ ...prev, [type]: null }));
    try {
      await managementPortalService.downloadReport(type, format, filters[type]);
    } catch (error) {
      setErrors((prev) => ({ ...prev, [type]: failureMessage(error) }));
    } finally {
      setBusy(null);
    }
  };

  if (permissions === null) {
    return (
      <div className="page-loading" style={{ padding: '2rem', color: 'var(--text-muted)', fontSize: '0.875rem' }}>
        Loading...
      </div>
    );
  }

  const visibleGroups = REPORT_GROUPS.filter((group) => permissions[group.permission] === true);

  return (
    <div>
      <section style={{ marginBottom: '1.5rem' }}>
        <h1 style={{ fontSize: '1.25rem', fontWeight: 700, color: 'var(--text-main)' }}>Report Centre</h1>
      </section>

      {visibleGroups.length === 0 && (
        <div className="empty-state"><div className="empty-state-title">No reports have been enabled for your account</div></div>
      )}

      {visibleGroups.map((group) => (
        <section key={group.permission} style={{ marginBottom: '1.5rem' }}>
          <h2 style={{ fontSize: '1rem', fontWeight: 650, color: 'var(--text-main)', marginBottom: '0.75rem' }}>{group.title}</h2>
          {group.reports.map((report) => (
            <div key={report.type} className="card" style={{ marginBottom: '0.75rem' }}>
              <div className="card-body">
                <div style={{ fontWeight: 600, color: 'var(--text-main)', marginBottom: '0.5rem' }}>{report.label}</div>
                {report.note && (
                  <div style={{ fontSize: '0.75rem', color: 'var(--text-muted)', marginBottom: '0.5rem' }}>{report.note}</div>
                )}
                <div style={{ display: 'flex', gap: '0.75rem', flexWrap: 'wrap', alignItems: 'flex-end' }}>
                  {report.filters.map((field) => (
                    <div key={field} className="form-group" style={{ marginBottom: 0 }}>
                      <label className="form-label">{FIELDS[field].label}</label>
                      <input
                        type={FIELDS[field].type}
                        className="form-input"
                        placeholder={FIELDS[field].placeholder}
                        value={filters[report.type]?.[field] || ''}
                        onChange={(e) => setFilter(report.type, field, e.target.value)}
                      />
                    </div>
                  ))}
                  <button
                    className="btn btn-primary btn-sm"
                    disabled={busy !== null}
                    onClick={() => download(report.type, 'pdf')}
                  >
                    {busy === `${report.type}:pdf` ? 'Preparing...' : 'Download PDF'}
                  </button>
                  <button
                    className="btn btn-secondary btn-sm"
                    disabled={busy !== null}
                    onClick={() => download(report.type, 'excel')}
                  >
                    {busy === `${report.type}:excel` ? 'Preparing...' : 'Download Excel'}
                  </button>
                </div>
                {errors[report.type] && (
                  <div style={{ marginTop: '0.5rem', fontSize: '0.8125rem', color: 'var(--danger, #dc2626)' }}>{errors[report.type]}</div>
                )}
              </div>
            </div>
          ))}
        </section>
      ))}
    </div>
  );
};
