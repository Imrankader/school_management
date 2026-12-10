import React, { useState, useMemo } from 'react';
import { GraduationCap, Search, Eye, Trophy } from 'lucide-react';
import { BoardResultDetailsModal } from './BoardResultDetailsModal';

const BOARD_OPTIONS = [
  { value: 'STATE_BOARD', label: 'State Board' },
  { value: 'CBSE', label: 'CBSE' },
  { value: 'ICSE', label: 'ICSE' },
  { value: 'IB', label: 'IB' },
  { value: 'CAMBRIDGE', label: 'Cambridge' },
];

const boardLabel = (val) => BOARD_OPTIONS.find((b) => b.value === val)?.label || val;
const compareClass = (a, b) => (a.length - b.length) || a.localeCompare(b);

const ResultsTable = ({ rows, loading, emptyMessage, showSchoolColumn, onView }) => (
  <div className="table-container" style={{ border: 'none', borderRadius: 0 }}>
    <table className="table">
      <thead>
        <tr>
          <th>S.No</th>
          <th>Student Name</th>
          {showSchoolColumn && <th>School</th>}
          <th>Board</th>
          <th>Class</th>
          <th>Academic Year</th>
          <th>Total</th>
          <th style={{ textAlign: 'right' }}>Action</th>
        </tr>
      </thead>
      <tbody>
        {loading ? (
          <tr><td colSpan={showSchoolColumn ? 8 : 7} style={{ textAlign: 'center', color: 'var(--text-muted)', padding: '2.5rem' }}>Loading...</td></tr>
        ) : rows.length === 0 ? (
          <tr>
            <td colSpan={showSchoolColumn ? 8 : 7} style={{ textAlign: 'center', color: 'var(--text-muted)', padding: '2.5rem' }}>
              {emptyMessage}
            </td>
          </tr>
        ) : (
          rows.map((r, idx) => (
            <tr key={r.id}>
              <td>{idx + 1}</td>
              <td>
                <div style={{ display: 'flex', alignItems: 'center', gap: '0.6rem' }}>
                  {r.photo ? (
                    <img src={r.photo} alt="" style={{ width: '32px', height: '32px', borderRadius: '50%', objectFit: 'cover', border: '1px solid var(--border-color)', flexShrink: 0 }} />
                  ) : (
                    <div style={{ width: '32px', height: '32px', borderRadius: '50%', background: 'var(--bg-secondary, #f1f5f9)', flexShrink: 0 }} />
                  )}
                  <div>
                    <div style={{ fontWeight: 600 }}>{r.studentName}</div>
                    {r.admissionNumber && (
                      <div style={{ fontSize: '0.72rem', color: 'var(--text-muted)' }}>Adm: {r.admissionNumber}</div>
                    )}
                  </div>
                </div>
              </td>
              {showSchoolColumn && (
                <td>
                  <span className="badge badge-secondary" style={{ fontSize: '0.75rem' }}>
                    {r.schoolName || 'Unknown school'}
                  </span>
                </td>
              )}
              <td>{boardLabel(r.board)}</td>
              <td>{r.standard}</td>
              <td>{r.academicYear}</td>
              <td style={{ fontWeight: 700 }}>{r.totalMarks}</td>
              <td style={{ textAlign: 'right' }}>
                <button type="button" className="btn btn-secondary btn-sm" onClick={() => onView(r)}>
                  <Eye size={13} /> View
                </button>
              </td>
            </tr>
          ))
        )}
      </tbody>
    </table>
  </div>
);

/**
 * Read-only board results view — table style matching the Admin portal. Shared by Admin, Parent
 * and Teacher portals. Split into the viewer's own school's results (ranked and counted on their
 * own, never affected by what other schools share in) and results other schools have shared with
 * this one, each clearly tagged with its real/owning school's name.
 */
export const BoardResultsView = ({ results = [], loading = false, ownSchoolId = null }) => {
  const [boardFilter, setBoardFilter] = useState('');
  const [classFilter, setClassFilter] = useState('');
  const [yearFilter, setYearFilter] = useState('');
  const [search, setSearch] = useState('');
  const [viewing, setViewing] = useState(null);

  const classOptions = useMemo(
    () => [...new Set(results.map((r) => r.standard).filter(Boolean))].sort(compareClass),
    [results]
  );
  const yearOptions = useMemo(
    () => [...new Set(results.map((r) => r.academicYear).filter(Boolean))].sort().reverse(),
    [results]
  );

  const filtered = useMemo(() => {
    const term = search.trim().toLowerCase();
    return results
      .filter((r) => !boardFilter || r.board === boardFilter)
      .filter((r) => !classFilter || r.standard === classFilter)
      .filter((r) => !yearFilter || r.academicYear === yearFilter)
      .filter((r) => !term
        || (r.studentName || '').toLowerCase().includes(term)
        || (r.admissionNumber || '').toLowerCase().includes(term));
  }, [results, boardFilter, classFilter, yearFilter, search]);

  // Own school's results rank and count on their own — never alongside what other schools share in.
  const ownResults = useMemo(() => {
    if (ownSchoolId === null || ownSchoolId === undefined) return filtered;
    return filtered
      .filter((r) => String(r.schoolId) === String(ownSchoolId))
      .sort((a, b) => (Number(b.totalMarks) || 0) - (Number(a.totalMarks) || 0)
        || (a.studentName || '').localeCompare(b.studentName || ''));
  }, [filtered, ownSchoolId]);

  const sharedResults = useMemo(() => {
    if (ownSchoolId === null || ownSchoolId === undefined) return [];
    return filtered
      .filter((r) => String(r.schoolId) !== String(ownSchoolId))
      .sort((a, b) => (Number(b.totalMarks) || 0) - (Number(a.totalMarks) || 0)
        || (a.studentName || '').localeCompare(b.studentName || ''));
  }, [filtered, ownSchoolId]);

  const anyFilter = boardFilter || classFilter || yearFilter || search.trim();
  const splitBySchool = ownSchoolId !== null && ownSchoolId !== undefined;

  return (
    <div className="card">
      <div className="card-header" style={{ flexWrap: 'wrap', gap: '0.5rem' }}>
        <h3 className="card-title" style={{ display: 'flex', alignItems: 'center', gap: '0.45rem' }}>
          <GraduationCap size={15} color="var(--primary)" />
          Board Results
        </h3>
        <div style={{ display: 'flex', alignItems: 'center', gap: '0.5rem' }}>
          {anyFilter && (
            <button
              type="button"
              className="btn btn-secondary btn-sm"
              onClick={() => { setBoardFilter(''); setClassFilter(''); setYearFilter(''); setSearch(''); }}
            >
              Clear filters
            </button>
          )}
          <span className="badge badge-secondary">{filtered.length} Result{filtered.length !== 1 ? 's' : ''}</span>
        </div>
      </div>

      {/* Filters */}
      <div
        style={{
          display: 'grid',
          gridTemplateColumns: 'repeat(auto-fit, minmax(160px, 1fr))',
          gap: '0.75rem',
          padding: '0.9rem 1.25rem',
          borderBottom: '1px solid var(--border-subtle)',
        }}
      >
        <select className="form-select" value={boardFilter} onChange={(e) => setBoardFilter(e.target.value)}>
          <option value="">All Boards</option>
          {BOARD_OPTIONS.map((b) => <option key={b.value} value={b.value}>{b.label}</option>)}
        </select>
        <select className="form-select" value={classFilter} onChange={(e) => setClassFilter(e.target.value)}>
          <option value="">All Classes</option>
          {classOptions.map((c) => <option key={c} value={c}>Class {c}</option>)}
        </select>
        <select className="form-select" value={yearFilter} onChange={(e) => setYearFilter(e.target.value)}>
          <option value="">All Years</option>
          {yearOptions.map((y) => <option key={y} value={y}>{y}</option>)}
        </select>
        <div style={{ position: 'relative' }}>
          <Search size={14} style={{ position: 'absolute', left: '0.6rem', top: '50%', transform: 'translateY(-50%)', color: 'var(--text-muted)', pointerEvents: 'none' }} />
          <input
            type="text"
            className="form-input"
            style={{ paddingLeft: '1.9rem' }}
            placeholder="Search by name or admission no…"
            value={search}
            onChange={(e) => setSearch(e.target.value)}
          />
        </div>
      </div>

      {!splitBySchool ? (
        <ResultsTable
          rows={filtered}
          loading={loading}
          emptyMessage={results.length === 0 ? 'No board results published yet.' : 'No results match your filters.'}
          showSchoolColumn={false}
          onView={setViewing}
        />
      ) : (
        <>
          <div style={{ padding: '0.9rem 1.25rem 0.4rem', fontSize: '0.78rem', fontWeight: 700, color: 'var(--text-secondary)', display: 'flex', alignItems: 'center', gap: '0.4rem' }}>
            <GraduationCap size={14} /> My School Results
            <span className="badge badge-secondary" style={{ fontWeight: 600 }}>{ownResults.length}</span>
          </div>
          <ResultsTable
            rows={ownResults}
            loading={loading}
            emptyMessage="No board results published yet for this school."
            showSchoolColumn={false}
            onView={setViewing}
          />

          {(loading || sharedResults.length > 0) && (
            <>
              <div style={{ padding: '1.1rem 1.25rem 0.4rem', fontSize: '0.78rem', fontWeight: 700, color: 'var(--text-secondary)', display: 'flex', alignItems: 'center', gap: '0.4rem', borderTop: '1px solid var(--border-subtle)' }}>
                <Trophy size={14} /> Inter-School Achievers
                <span className="badge badge-secondary" style={{ fontWeight: 600 }}>{sharedResults.length}</span>
              </div>
              <div style={{ padding: '0 1.25rem 0.5rem', fontSize: '0.72rem', color: 'var(--text-muted)' }}>
                Shared from other schools — not counted in this school's own results or rankings.
              </div>
              <ResultsTable
                rows={sharedResults}
                loading={loading}
                emptyMessage="No results have been shared with this school yet."
                showSchoolColumn
                onView={setViewing}
              />
            </>
          )}
        </>
      )}

      <BoardResultDetailsModal result={viewing} onClose={() => setViewing(null)} />
    </div>
  );
};
