import React, { useEffect, useState } from 'react';
import { Eye } from 'lucide-react';
import { managementPortalService } from '../../services/managementPortalService';
import { Modal } from '../../components/common/Modal';
import { StudentPhoto, MissingPhotoAlert } from '../../components/common/StudentPhoto';
import { CLASS_CONFIG, toDisplayClassName } from '../../utils/academicClassOrder';

const PAGE_SIZE = 20;

// Phone numbers and address arrive as null when the account lacks SENSITIVE_DATA, so they show as "-".
const show = (value) => (value === null || value === undefined || value === '' ? '-' : String(value));

// Read-only Students page for the School Management Portal (business-modules plan, Task 1).
// Mirrors the Admin Students page's filters and pagination shape, but with no Add/Edit/Delete
// control anywhere in this file -- not hidden by a role check, simply never written.
export const ManagementStudentsPage = () => {
  const [search, setSearch] = useState('');
  const [className, setClassName] = useState('');
  const [section, setSection] = useState('');
  const [status, setStatus] = useState('All');
  const [page, setPage] = useState(1);
  const [rows, setRows] = useState([]);
  const [pagination, setPagination] = useState({ total: 0, totalPages: 1 });
  const [loading, setLoading] = useState(true);
  const [selected, setSelected] = useState(null);
  const [sectionOptions, setSectionOptions] = useState([]);

  // Sections the school's students actually use in the chosen class.
  useEffect(() => {
    if (!className) { setSectionOptions([]); return; }
    let active = true;
    managementPortalService.getStudentSections(className)
      .then((res) => { if (active) setSectionOptions(res?.data || []); })
      .catch(() => { if (active) setSectionOptions([]); });
    return () => { active = false; };
  }, [className]);

  useEffect(() => {
    let active = true;
    setLoading(true);
    managementPortalService.getStudents({ search, className, section, status, page, pageSize: PAGE_SIZE })
      .then((res) => {
        if (!active) return;
        if (res.success && res.data) {
          setRows(res.data.data || []);
          setPagination(res.data.pagination || { total: 0, totalPages: 1 });
        }
      })
      .catch(() => {})
      .finally(() => {
        if (active) setLoading(false);
      });
    return () => {
      active = false;
    };
  }, [search, className, section, status, page]);

  const handleFilterChange = (setter) => (e) => {
    setter(e.target.value);
    setPage(1);
  };

  return (
    <div>
      <section style={{ marginBottom: '1.5rem' }}>
        <h1 style={{ fontSize: '1.25rem', fontWeight: 700, color: 'var(--text-main)' }}>Students</h1>
      </section>

      <div style={{ display: 'flex', gap: '0.75rem', marginBottom: '1rem', flexWrap: 'wrap' }}>
        <div className="form-group" style={{ marginBottom: 0, minWidth: '200px' }}>
          <label className="form-label">Search</label>
          <input className="form-input" value={search} onChange={handleFilterChange(setSearch)} placeholder="Name or admission number" />
        </div>
        <div className="form-group" style={{ marginBottom: 0, minWidth: '140px' }}>
          <label className="form-label">Class</label>
          <select className="form-select" value={className} onChange={(e) => { setClassName(e.target.value); setSection(''); setPage(1); }}>
            <option value="">All Classes</option>
            {CLASS_CONFIG.map((c) => (
              <option key={c.internalValue} value={c.internalValue}>{c.displayLabel}</option>
            ))}
          </select>
        </div>
        <div className="form-group" style={{ marginBottom: 0, minWidth: '120px' }}>
          <label className="form-label">Section</label>
          <select className="form-select" value={section} onChange={handleFilterChange(setSection)} disabled={!className}>
            <option value="">{className ? 'All Sections' : 'Select class first'}</option>
            {sectionOptions.map((s) => (<option key={s} value={s}>{s}</option>))}
          </select>
        </div>
        <div className="form-group" style={{ marginBottom: 0, minWidth: '140px' }}>
          <label className="form-label">Status</label>
          <select className="form-select" value={status} onChange={handleFilterChange(setStatus)}>
            <option value="All">All</option>
            <option value="Active">Active</option>
            <option value="Inactive">Inactive</option>
          </select>
        </div>
      </div>

      <div className="table-container">
        <div className="table-responsive">
          <table className="table">
            <thead>
              <tr>
                <th>Admission No.</th>
                <th>Name</th>
                <th>Class</th>
                <th>Section</th>
                <th>Contact</th>
                <th>Status</th>
                <th>Action</th>
              </tr>
            </thead>
            <tbody>
              {!loading && rows.map((student) => (
                <tr key={student.id}>
                  <td>{student.admissionNumber}</td>
                  <td>{student.name}</td>
                  <td>{toDisplayClassName(student.className)}</td>
                  <td>{student.section}</td>
                  <td>{student.contactNumber || '-'}</td>
                  <td>{student.isActive ? 'Active' : 'Inactive'}</td>
                  <td>
                    <button type="button" className="btn btn-secondary btn-sm" onClick={() => setSelected(student)}>
                      <Eye size={13} /> View
                    </button>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
        {!loading && rows.length === 0 && (
          <div className="empty-state">
            <div className="empty-state-title">No students found</div>
          </div>
        )}
      </div>

      {pagination.totalPages > 1 && (
        <div style={{ display: 'flex', justifyContent: 'center', gap: '0.5rem', marginTop: '1rem', alignItems: 'center' }}>
          <button type="button" className="btn btn-secondary btn-sm" disabled={page <= 1} onClick={() => setPage((p) => p - 1)}>
            Previous
          </button>
          <span style={{ fontSize: '0.8125rem', color: 'var(--text-muted)' }}>
            Page {page} of {pagination.totalPages}
          </span>
          <button type="button" className="btn btn-secondary btn-sm" disabled={page >= pagination.totalPages} onClick={() => setPage((p) => p + 1)}>
            Next
          </button>
        </div>
      )}

      <Modal
        isOpen={!!selected}
        onClose={() => setSelected(null)}
        title="Student Details"
        maxWidth="640px"
        footer={<button type="button" className="btn btn-secondary" onClick={() => setSelected(null)}>Close</button>}
      >
        {selected && (
          <div>
            <div style={{ marginBottom: '0.85rem' }}><MissingPhotoAlert student={selected} /></div>
            <div style={{ display: 'flex', alignItems: 'center', gap: '1rem', marginBottom: '1rem' }}>
              <StudentPhoto student={selected} size={72} />
              <div>
                <h2 style={{ fontSize: '1.125rem', fontWeight: 700, color: 'var(--text-main)', margin: '0 0 0.25rem' }}>{selected.name}</h2>
                <div style={{ color: 'var(--text-muted)', fontSize: '0.8125rem' }}>
                  Admission No. {show(selected.admissionNumber)} · {selected.isActive ? 'Active' : 'Inactive'}
                </div>
              </div>
            </div>
            <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(min(200px, 100%), 1fr))', gap: '0.75rem 1.25rem' }}>
              {[
                ['Class', selected.className],
                ['Section', selected.section],
                ['Gender', selected.gender],
                ['Date of Birth', selected.dateOfBirth],
                ['Blood Group', selected.bloodGroup],
                ['Joining Date', selected.joiningDate],
                ['Father', selected.fatherName],
                ['Mother', selected.motherName],
                ['Guardian', selected.guardianName],
                ['Student Phone', selected.contactNumber || selected.phoneNumber],
                ['Father Mobile', selected.fatherMobileNumber],
                ['Mother Mobile', selected.motherMobileNumber],
                ['Guardian Mobile', selected.guardianMobileNumber],
                ['Address', selected.address],
              ].map(([label, value]) => (
                <div key={label}>
                  <div style={{ fontSize: '0.6875rem', textTransform: 'uppercase', letterSpacing: '0.04em', color: 'var(--text-muted)' }}>{label}</div>
                  <div style={{ fontSize: '0.875rem', color: 'var(--text-main)' }}>{show(value)}</div>
                </div>
              ))}
            </div>
          </div>
        )}
      </Modal>
    </div>
  );
};
