import React, { useState, useEffect, useMemo } from 'react';
import { leaveService } from '../../services/leaveService';
import { Breadcrumb } from '../../components/common/Breadcrumb';
import { toDisplayClassName } from '../../utils/academicClassOrder';
import {
  Users,
  Search,
  RefreshCw,
  FileText,
  Calendar,
  X,
} from 'lucide-react';

// Local date: toISOString() is UTC and would still say "yesterday" until 5:30 AM IST, when the school day starts.
const today = () => {
  const d = new Date();
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`;
};

export const StudentsOnLeavePage = () => {
  const [allRecords, setAllRecords] = useState([]);
  const [loading, setLoading] = useState(true);

  // Filters
  const [filterDate, setFilterDate] = useState(today());
  const [filterClass, setFilterClass] = useState('');
  const [filterSection, setFilterSection] = useState('');
  const [filterSession, setFilterSession] = useState('');
  const [search, setSearch] = useState('');

  const load = async () => {
    try {
      setLoading(true);
      const res = await leaveService.getAll();
      setAllRecords(res?.success && Array.isArray(res.data) ? res.data : []);
    } catch {
      setAllRecords([]);
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => { load(); }, []);

  // All unique classes in the full dataset
  const classOptions = useMemo(() => {
    const set = new Set(allRecords.map((r) => r.className).filter(Boolean));
    return [...set].sort();
  }, [allRecords]);

  // Sections available for the selected class (or all)
  const sectionOptions = useMemo(() => {
    const src = filterClass ? allRecords.filter((r) => r.className === filterClass) : allRecords;
    const set = new Set(src.map((r) => r.section).filter(Boolean));
    return [...set].sort();
  }, [allRecords, filterClass]);

  const filtered = useMemo(() => {
    const term = search.trim().toLowerCase();
    return allRecords.filter((r) => {
      const ld = r.leaveDate || r.startDate || '';
      if (filterDate && ld !== filterDate) return false;
      if (filterClass && r.className !== filterClass) return false;
      if (filterSection && (r.section || '') !== filterSection) return false;
      if (filterSession && (r.session || '') !== filterSession) return false;
      if (term) {
        const name = (r.studentName || '').toLowerCase();
        const adm = (r.admissionNo || '').toLowerCase();
        const cls = (r.className || '').toLowerCase();
        const reason = (r.reason || '').toLowerCase();
        if (!name.includes(term) && !adm.includes(term) && !cls.includes(term) && !reason.includes(term)) return false;
      }
      return true;
    });
  }, [allRecords, filterDate, filterClass, filterSection, filterSession, search]);

  // Summary stats
  const byClass = useMemo(() => {
    const map = {};
    filtered.forEach((r) => {
      const cls = r.className ? toDisplayClassName(r.className) : 'Unknown';
      map[cls] = (map[cls] || 0) + 1;
    });
    return Object.entries(map).sort((a, b) => b[1] - a[1]);
  }, [filtered]);

  const sessionCounts = useMemo(() => {
    const map = { 'Full Day': 0, 'Morning': 0, 'Afternoon': 0, Other: 0 };
    filtered.forEach((r) => {
      const s = (r.session || '').trim();
      if (!s) map['Full Day']++;
      else if (/morning/i.test(s)) map['Morning']++;
      else if (/afternoon/i.test(s)) map['Afternoon']++;
      else map['Other']++;
    });
    return map;
  }, [filtered]);

  const clearFilters = () => {
    setFilterDate(today());
    setFilterClass('');
    setFilterSection('');
    setFilterSession('');
    setSearch('');
  };

  const hasNonDefaultFilter = filterDate !== today() || filterClass || filterSection || filterSession || search;

  return (
    <div>
      <Breadcrumb items={[{ label: 'Students', href: '/admin/students' }, { label: 'On Leave' }]} />

      {/* Page Header */}
      <div className="page-header" style={{ marginBottom: '1.25rem' }}>
        <div>
          <h1 className="page-title">Students on Leave</h1>
          <p className="page-subtitle">Overview and filtered list of student absences.</p>
        </div>
        <div style={{ display: 'flex', gap: '0.5rem', alignItems: 'center' }}>
          {hasNonDefaultFilter && (
            <button className="btn btn-secondary btn-sm" onClick={clearFilters}>
              <X size={13} /> Reset Filters
            </button>
          )}
          <button className="btn btn-secondary btn-sm" onClick={load} disabled={loading}>
            <RefreshCw size={13} className={loading ? 'animate-spin' : ''} />
            <span>Refresh</span>
          </button>
        </div>
      </div>

      {/* Summary Cards */}
      <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fill, minmax(160px, 1fr))', gap: '0.75rem', marginBottom: '1.25rem' }}>
        <div className="card" style={{ padding: '1rem', textAlign: 'center' }}>
          <div style={{ fontSize: '1.75rem', fontWeight: 700, color: 'var(--primary)' }}>{filtered.length}</div>
          <div style={{ fontSize: '0.8125rem', color: 'var(--text-muted)', marginTop: '0.2rem' }}>Total on Leave</div>
        </div>
        <div className="card" style={{ padding: '1rem', textAlign: 'center' }}>
          <div style={{ fontSize: '1.75rem', fontWeight: 700, color: 'var(--warning)' }}>{byClass.length}</div>
          <div style={{ fontSize: '0.8125rem', color: 'var(--text-muted)', marginTop: '0.2rem' }}>Classes Affected</div>
        </div>
        <div className="card" style={{ padding: '1rem', textAlign: 'center' }}>
          <div style={{ fontSize: '1.75rem', fontWeight: 700, color: 'var(--success)' }}>{sessionCounts['Full Day']}</div>
          <div style={{ fontSize: '0.8125rem', color: 'var(--text-muted)', marginTop: '0.2rem' }}>Full Day</div>
        </div>
        <div className="card" style={{ padding: '1rem', textAlign: 'center' }}>
          <div style={{ fontSize: '1.75rem', fontWeight: 700, color: 'var(--info, var(--primary))' }}>
            {sessionCounts['Morning'] + sessionCounts['Afternoon'] + sessionCounts['Other']}
          </div>
          <div style={{ fontSize: '0.8125rem', color: 'var(--text-muted)', marginTop: '0.2rem' }}>Half Day</div>
        </div>
      </div>

      {/* Class Breakdown */}
      {byClass.length > 0 && (
        <div className="card" style={{ padding: '1rem', marginBottom: '1.25rem' }}>
          <div style={{ fontSize: '0.8125rem', fontWeight: 600, color: 'var(--text-secondary)', marginBottom: '0.65rem' }}>
            By Class
          </div>
          <div style={{ display: 'flex', flexWrap: 'wrap', gap: '0.4rem' }}>
            {byClass.map(([cls, count]) => (
              <span
                key={cls}
                className="badge badge-primary"
                style={{ cursor: 'pointer', fontSize: '0.8rem', padding: '0.3rem 0.65rem' }}
                onClick={() => setFilterClass(allRecords.find((r) => toDisplayClassName(r.className) === cls)?.className || '')}
                title={`Filter by ${cls}`}
              >
                {cls} — {count}
              </span>
            ))}
          </div>
        </div>
      )}

      {/* Filters */}
      <div className="card" style={{ padding: '0.75rem 1rem', marginBottom: '1rem', display: 'flex', flexWrap: 'wrap', alignItems: 'center', gap: '0.65rem' }}>
        <Search size={15} style={{ color: 'var(--text-muted)', flexShrink: 0 }} />
        <input
          type="text"
          className="form-input"
          placeholder="Search name, admission no, class, reason..."
          value={search}
          onChange={(e) => setSearch(e.target.value)}
          style={{ flex: 1, minWidth: '180px', border: 'none', padding: '0.25rem 0', boxShadow: 'none' }}
        />
        <input
          type="date"
          className="form-input"
          value={filterDate}
          onChange={(e) => setFilterDate(e.target.value)}
          style={{ width: 'auto' }}
          title="Filter by date"
        />
        <select
          className="form-input"
          value={filterClass}
          onChange={(e) => { setFilterClass(e.target.value); setFilterSection(''); }}
          style={{ width: 'auto' }}
        >
          <option value="">All Classes</option>
          {classOptions.map((c) => (
            <option key={c} value={c}>{toDisplayClassName(c)}</option>
          ))}
        </select>
        {sectionOptions.length > 0 && (
          <select
            className="form-input"
            value={filterSection}
            onChange={(e) => setFilterSection(e.target.value)}
            style={{ width: 'auto' }}
          >
            <option value="">All Sections</option>
            {sectionOptions.map((s) => <option key={s} value={s}>{s}</option>)}
          </select>
        )}
        <select
          className="form-input"
          value={filterSession}
          onChange={(e) => setFilterSession(e.target.value)}
          style={{ width: 'auto' }}
        >
          <option value="">All Sessions</option>
          <option value="">Full Day</option>
          <option value="Morning Session">Morning Session</option>
          <option value="Afternoon Session">Afternoon Session</option>
        </select>
      </div>

      {/* Student List */}
      <div className="table-container">
        <table className="table" style={{ width: '100%', minWidth: '780px' }}>
          <thead>
            <tr>
              <th style={{ width: '52px' }}>S.No</th>
              <th>Student Name</th>
              <th>Admission No</th>
              <th>Class & Section</th>
              <th>Date</th>
              <th>Session</th>
              <th>Reason</th>
              <th>Recorded By</th>
            </tr>
          </thead>
          <tbody>
            {loading ? (
              <tr>
                <td colSpan="8" style={{ textAlign: 'center', color: 'var(--text-muted)', padding: '3rem' }}>
                  <RefreshCw size={22} style={{ opacity: 0.4, display: 'block', margin: '0 auto 0.5rem', animation: 'spin 1s linear infinite' }} />
                  Loading records...
                </td>
              </tr>
            ) : filtered.length === 0 ? (
              <tr>
                <td colSpan="8" style={{ textAlign: 'center', color: 'var(--text-muted)', padding: '3rem' }}>
                  <FileText size={32} style={{ opacity: 0.3, display: 'block', margin: '0 auto 0.5rem' }} />
                  <div style={{ fontWeight: 600, color: 'var(--text-secondary)' }}>No students on leave</div>
                  <div style={{ fontSize: '0.8125rem', marginTop: '0.25rem' }}>
                    {filterDate === today() ? 'No absences recorded for today.' : `No absences recorded for ${filterDate}.`}
                  </div>
                </td>
              </tr>
            ) : (
              filtered.map((r, idx) => {
                const rawClass = r.className;
                const section = r.section || '';
                const classDisplay = rawClass ? `${toDisplayClassName(rawClass)}${section ? ` (${section})` : ''}` : '—';
                return (
                  <tr key={r.recordId || r.id}>
                    <td><strong>{idx + 1}</strong></td>
                    <td style={{ fontWeight: 600, color: 'var(--text-primary)' }}>{r.studentName || `Student #${r.studentId}`}</td>
                    <td style={{ fontSize: '0.875rem', color: 'var(--text-muted)' }}>{r.admissionNo || '—'}</td>
                    <td><span className="badge badge-primary">{classDisplay}</span></td>
                    <td style={{ fontWeight: 600 }}>{r.leaveDate || r.startDate || '—'}</td>
                    <td style={{ fontSize: '0.8125rem' }}>{r.session || 'Full Day'}</td>
                    <td style={{ maxWidth: '260px', fontSize: '0.875rem' }}>{r.reason || '—'}</td>
                    <td>
                      <span className={`badge ${r.recordedBy === 'ADMIN' ? 'badge-warning' : 'badge-secondary'}`}>
                        {r.recordedBy === 'ADMIN' ? 'Admin' : 'Parent'}
                      </span>
                    </td>
                  </tr>
                );
              })
            )}
          </tbody>
        </table>
      </div>

      {!loading && filtered.length > 0 && (
        <div style={{ textAlign: 'right', fontSize: '0.8125rem', color: 'var(--text-muted)', marginTop: '0.5rem' }}>
          Showing {filtered.length} record{filtered.length !== 1 ? 's' : ''}
        </div>
      )}
    </div>
  );
};
