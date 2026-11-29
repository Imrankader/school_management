import React, { useState, useEffect, useMemo } from 'react';
import { leaveService } from '../../services/leaveService';
import { Breadcrumb } from '../../components/common/Breadcrumb';
import { Users, Search, RefreshCw, FileText, X } from 'lucide-react';

// Local date: toISOString() is UTC and would still say "yesterday" until 5:30 AM IST, when the school day starts.
const today = () => {
  const d = new Date();
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`;
};

export const StaffOnLeavePage = () => {
  const [allRecords, setAllRecords] = useState([]);
  const [loading, setLoading] = useState(true);

  const [filterDate, setFilterDate] = useState(today());
  const [filterSession, setFilterSession] = useState('');
  const [search, setSearch] = useState('');

  const load = async () => {
    try {
      setLoading(true);
      const res = await leaveService.getAllTeacherLeave();
      setAllRecords(res?.success && Array.isArray(res.data) ? res.data : []);
    } catch {
      setAllRecords([]);
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => { load(); }, []);

  const filtered = useMemo(() => {
    const term = search.trim().toLowerCase();
    return allRecords.filter((r) => {
      const ld = r.leaveDate || r.startDate || '';
      if (filterDate && ld !== filterDate) return false;
      if (filterSession && (r.session || '') !== filterSession) return false;
      if (term) {
        const name = (r.teacherName || '').toLowerCase();
        const reason = (r.reason || '').toLowerCase();
        if (!name.includes(term) && !reason.includes(term)) return false;
      }
      return true;
    });
  }, [allRecords, filterDate, filterSession, search]);

  const sessionCounts = useMemo(() => {
    const map = { 'Full Day': 0, 'Half Day': 0 };
    filtered.forEach((r) => {
      if (!r.session || r.session.trim() === '') map['Full Day']++;
      else map['Half Day']++;
    });
    return map;
  }, [filtered]);

  const hasNonDefaultFilter = filterDate !== today() || filterSession || search;

  return (
    <div>
      <Breadcrumb items={[{ label: 'Staff Accounts', href: '/admin/staff' }, { label: 'On Leave' }]} />

      <div className="page-header" style={{ marginBottom: '1.25rem' }}>
        <div>
          <h1 className="page-title">Staff on Leave</h1>
          <p className="page-subtitle">Overview of staff / teacher absences by date.</p>
        </div>
        <div style={{ display: 'flex', gap: '0.5rem', alignItems: 'center' }}>
          {hasNonDefaultFilter && (
            <button className="btn btn-secondary btn-sm" onClick={() => { setFilterDate(today()); setFilterSession(''); setSearch(''); }}>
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
          <div style={{ fontSize: '1.75rem', fontWeight: 700, color: 'var(--success)' }}>{sessionCounts['Full Day']}</div>
          <div style={{ fontSize: '0.8125rem', color: 'var(--text-muted)', marginTop: '0.2rem' }}>Full Day</div>
        </div>
        <div className="card" style={{ padding: '1rem', textAlign: 'center' }}>
          <div style={{ fontSize: '1.75rem', fontWeight: 700, color: 'var(--warning)' }}>{sessionCounts['Half Day']}</div>
          <div style={{ fontSize: '0.8125rem', color: 'var(--text-muted)', marginTop: '0.2rem' }}>Half Day</div>
        </div>
      </div>

      {/* Filters */}
      <div className="card" style={{ padding: '0.75rem 1rem', marginBottom: '1rem', display: 'flex', flexWrap: 'wrap', alignItems: 'center', gap: '0.65rem' }}>
        <Search size={15} style={{ color: 'var(--text-muted)', flexShrink: 0 }} />
        <input
          type="text"
          className="form-input"
          placeholder="Search staff name or reason..."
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
          value={filterSession}
          onChange={(e) => setFilterSession(e.target.value)}
          style={{ width: 'auto' }}
        >
          <option value="">All Sessions</option>
          <option value="Morning Session">Morning Session</option>
          <option value="Afternoon Session">Afternoon Session</option>
        </select>
      </div>

      {/* Staff Leave Table */}
      <div className="table-container">
        <table className="table" style={{ width: '100%', minWidth: '640px' }}>
          <thead>
            <tr>
              <th style={{ width: '52px' }}>S.No</th>
              <th>Staff Name</th>
              <th>Date</th>
              <th>Session</th>
              <th>Reason</th>
              <th>Submitted On</th>
            </tr>
          </thead>
          <tbody>
            {loading ? (
              <tr>
                <td colSpan="6" style={{ textAlign: 'center', color: 'var(--text-muted)', padding: '3rem' }}>
                  <RefreshCw size={22} style={{ opacity: 0.4, display: 'block', margin: '0 auto 0.5rem' }} />
                  Loading records...
                </td>
              </tr>
            ) : filtered.length === 0 ? (
              <tr>
                <td colSpan="6" style={{ textAlign: 'center', color: 'var(--text-muted)', padding: '3rem' }}>
                  <FileText size={32} style={{ opacity: 0.3, display: 'block', margin: '0 auto 0.5rem' }} />
                  <div style={{ fontWeight: 600, color: 'var(--text-secondary)' }}>No staff on leave</div>
                  <div style={{ fontSize: '0.8125rem', marginTop: '0.25rem' }}>
                    {filterDate === today() ? 'No staff absences recorded for today.' : `No staff absences for ${filterDate}.`}
                  </div>
                </td>
              </tr>
            ) : (
              filtered.map((r, idx) => {
                const submittedOn = r.submittedAt || r.createdAt
                  ? new Date(r.submittedAt || r.createdAt).toLocaleDateString('en-IN', { day: '2-digit', month: 'short', year: 'numeric' })
                  : '—';
                return (
                  <tr key={r.id}>
                    <td><strong>{idx + 1}</strong></td>
                    <td style={{ fontWeight: 600, color: 'var(--text-primary)' }}>{r.teacherName || '—'}</td>
                    <td style={{ fontWeight: 600 }}>{r.leaveDate || r.startDate || '—'}</td>
                    <td style={{ fontSize: '0.8125rem' }}>{r.session || 'Full Day'}</td>
                    <td style={{ maxWidth: '300px', fontSize: '0.875rem' }}>{r.reason || '—'}</td>
                    <td style={{ fontSize: '0.8125rem', color: 'var(--text-muted)' }}>{submittedOn}</td>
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
