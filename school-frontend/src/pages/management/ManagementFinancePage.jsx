import React, { useEffect, useMemo, useState } from 'react';
import { IndianRupee, Wallet, AlertCircle, Percent, Users } from 'lucide-react';
import { managementPortalService } from '../../services/managementPortalService';

const fmt = (n) => (n == null ? '-' : Number(n).toLocaleString('en-IN', { maximumFractionDigits: 2 }));
const rupee = (n) => (n == null ? '-' : `₹${fmt(n)}`);

const headingStyle = { fontSize: '1rem', fontWeight: 650, color: 'var(--text-main)', margin: '0 0 0.75rem' };
const sectionStyle = { marginBottom: '2rem' };

const STATUS_LABEL = { paid: 'Paid', partial: 'Partly paid', pending: 'Unpaid', unbilled: 'Not billed' };
const STATUS_STYLE = {
  paid: { background: '#dcfce7', color: '#166534' },
  partial: { background: '#fef3c7', color: '#92400e' },
  pending: { background: '#fee2e2', color: '#991b1b' },
  unbilled: { background: '#e2e8f0', color: '#475569' },
};

const StatusBadge = ({ status }) => (
  <span style={{ ...(STATUS_STYLE[status] || STATUS_STYLE.unbilled), padding: '0.15rem 0.55rem', borderRadius: '999px', fontSize: '0.75rem', fontWeight: 600, whiteSpace: 'nowrap' }}>
    {STATUS_LABEL[status] || status}
  </span>
);

const StatCard = ({ label, value, subtext, icon: Icon, tone }) => (
  <div className="stat-card">
    <div>
      <div className="stat-label">{label}</div>
      <div className="stat-value">{value}</div>
      {subtext && <div className="stat-subtext">{subtext}</div>}
    </div>
    <div className={`stat-icon ${tone}`}><Icon size={20} /></div>
  </div>
);

// Read-only Finance page: financial overview, collection summary for a date range, student-wise
// fee status (paid / unpaid) and recent payments with payment type and date filters.
// Per-student and per-payment amounts arrive as null unless the account has SENSITIVE_DATA.
export const ManagementFinancePage = () => {
  const [summary, setSummary] = useState([]);
  const [fromDate, setFromDate] = useState('');
  const [toDate, setToDate] = useState('');
  const [collection, setCollection] = useState(null);
  const [payments, setPayments] = useState([]);
  const [methodFilter, setMethodFilter] = useState('All');

  const [filter, setFilter] = useState('all');
  const [className, setClassName] = useState('');
  const [search, setSearch] = useState('');
  const [studentData, setStudentData] = useState({ counts: {}, amountsVisible: false, rows: [] });
  const [studentsLoading, setStudentsLoading] = useState(true);

  const dateError = fromDate && toDate && toDate < fromDate ? 'The "To" date cannot be before the "From" date.' : '';

  useEffect(() => {
    managementPortalService.getFinanceSummary()
      .then((res) => { if (res.success && res.data) setSummary(res.data); })
      .catch(() => {});
  }, []);

  useEffect(() => {
    if (dateError) return undefined;
    let active = true;
    const params = { fromDate: fromDate || undefined, toDate: toDate || undefined };
    managementPortalService.getFinanceCollection(params)
      .then((res) => { if (active && res.success && res.data) setCollection(res.data); })
      .catch(() => {});
    managementPortalService.getFinancePayments({ ...params, limit: 200 })
      .then((res) => { if (active && res.success && res.data) setPayments(res.data); })
      .catch(() => {});
    return () => { active = false; };
  }, [fromDate, toDate, dateError]);

  useEffect(() => {
    let active = true;
    setStudentsLoading(true);
    managementPortalService.getFinanceStudents({ filter, className: className || undefined, search: search || undefined })
      .then((res) => { if (active && res.success && res.data) setStudentData(res.data); })
      .catch(() => {})
      .finally(() => { if (active) setStudentsLoading(false); });
    return () => { active = false; };
  }, [filter, className, search]);

  const totals = useMemo(() => summary.reduce((acc, row) => ({
    students: acc.students + Number(row.totalStudents || 0),
    billed: acc.billed + Number(row.totalAmount || 0),
    paid: acc.paid + Number(row.totalPaidAmount || 0),
    due: acc.due + Number(row.totalOutstandingAmount || 0),
  }), { students: 0, billed: 0, paid: 0, due: 0 }), [summary]);

  const rate = totals.billed > 0 ? Math.round((totals.paid / totals.billed) * 1000) / 10 : 0;
  const counts = studentData.counts || {};
  const unpaidStudents = (counts.pending || 0) + (counts.partial || 0);

  const methods = useMemo(() => ['All', ...Array.from(new Set(payments.map((p) => p.paymentMethod).filter(Boolean)))], [payments]);
  const shownPayments = methodFilter === 'All' ? payments : payments.filter((p) => p.paymentMethod === methodFilter);

  const FILTERS = [
    ['all', 'All'],
    ['paid', `Paid (${counts.paid ?? 0})`],
    ['unpaid', `Unpaid (${unpaidStudents})`],
  ];

  return (
    <div>
      <section style={{ marginBottom: '1.5rem' }}>
        <h1 style={{ fontSize: '1.25rem', fontWeight: 700, color: 'var(--text-main)' }}>Finance</h1>
      </section>

      {/* 1. Financial overview */}
      <section style={sectionStyle}>
        <h2 style={headingStyle}>Financial Overview</h2>
        <div className="stat-grid">
          <StatCard label="Total billed" value={rupee(totals.billed)} subtext={`${totals.students} students`} icon={IndianRupee} tone="indigo" />
          <StatCard label="Collected" value={rupee(totals.paid)} subtext="Received so far" icon={Wallet} tone="emerald" />
          <StatCard label="Outstanding" value={rupee(totals.due)} subtext="Still to be collected" icon={AlertCircle} tone="rose" />
          <StatCard label="Collection rate" value={`${rate}%`} subtext="Collected of billed" icon={Percent} tone="amber" />
          <StatCard label="Fully paid students" value={counts.paid ?? 0} subtext={`${unpaidStudents} unpaid or partly paid`} icon={Users} tone="indigo" />
        </div>
      </section>

      <section style={sectionStyle}>
        <h2 style={headingStyle}>Class Billing Summary</h2>
        <div className="table-container">
          <div className="table-responsive">
            <table className="table">
              <thead>
                <tr><th>Class</th><th>Students</th><th>Total</th><th>Paid</th><th>Outstanding</th></tr>
              </thead>
              <tbody>
                {summary.map((row, idx) => (
                  <tr key={row.className || idx}>
                    <td>{row.className}</td>
                    <td>{row.totalStudents}</td>
                    <td>{fmt(row.totalAmount)}</td>
                    <td>{fmt(row.totalPaidAmount)}</td>
                    <td>{fmt(row.totalOutstandingAmount)}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
          {summary.length === 0 && <div className="empty-state"><div className="empty-state-title">No billing data</div></div>}
        </div>
      </section>

      {/* 2. Collection summary (date range) */}
      <section style={sectionStyle}>
        <h2 style={headingStyle}>Collection Summary</h2>
        <div style={{ display: 'flex', gap: '0.75rem', marginBottom: '0.5rem', flexWrap: 'wrap' }}>
          <div className="form-group" style={{ marginBottom: 0 }}>
            <label className="form-label">From</label>
            <input type="date" className="form-input" value={fromDate} onChange={(e) => setFromDate(e.target.value)} />
          </div>
          <div className="form-group" style={{ marginBottom: 0 }}>
            <label className="form-label">To</label>
            <input type="date" className="form-input" value={toDate} onChange={(e) => setToDate(e.target.value)} />
          </div>
          {(fromDate || toDate) && (
            <div style={{ alignSelf: 'flex-end' }}>
              <button type="button" className="btn btn-secondary btn-sm" onClick={() => { setFromDate(''); setToDate(''); }}>Reset</button>
            </div>
          )}
        </div>
        {dateError && <div style={{ color: '#b91c1c', fontSize: '0.8125rem', marginBottom: '0.5rem' }}>{dateError}</div>}
        <div style={{ color: 'var(--text-muted)', fontSize: '0.8125rem', marginBottom: '0.75rem' }}>
          {fromDate || toDate ? 'Showing payments in the selected dates.' : 'Showing all payments (pick dates to narrow down).'}
        </div>
        <div className="stat-grid" style={{ marginBottom: '1rem' }}>
          <StatCard label="Total collected" value={rupee(collection?.totalCollected ?? 0)} icon={Wallet} tone="emerald" />
          <StatCard label="Payments received" value={collection?.paymentCount ?? 0} icon={IndianRupee} tone="indigo" />
        </div>
        {(collection?.byMethod || []).length > 0 && (
          <div className="table-container">
            <div className="table-responsive">
              <table className="table">
                <thead><tr><th>Payment type</th><th>Payments</th><th>Amount</th></tr></thead>
                <tbody>
                  {collection.byMethod.map((m) => (
                    <tr key={m.method}><td>{m.method}</td><td>{m.payments}</td><td>{rupee(m.amount)}</td></tr>
                  ))}
                </tbody>
              </table>
            </div>
          </div>
        )}
      </section>

      {/* 3 + 4. Student fee status */}
      <section style={sectionStyle}>
        <h2 style={headingStyle}>Student Fee Status</h2>
        <div style={{ display: 'flex', gap: '0.5rem', marginBottom: '0.75rem', flexWrap: 'wrap' }}>
          {FILTERS.map(([key, label]) => (
            <button
              key={key}
              type="button"
              className={`btn btn-sm ${filter === key ? 'btn-primary' : 'btn-secondary'}`}
              onClick={() => setFilter(key)}
            >
              {label}
            </button>
          ))}
        </div>
        <div style={{ display: 'flex', gap: '0.75rem', marginBottom: '1rem', flexWrap: 'wrap' }}>
          <div className="form-group" style={{ marginBottom: 0, minWidth: '160px' }}>
            <label className="form-label">Class</label>
            <select className="form-select" value={className} onChange={(e) => setClassName(e.target.value)}>
              <option value="">All classes</option>
              {summary.map((row) => <option key={row.className} value={row.className}>{row.className}</option>)}
            </select>
          </div>
          <div className="form-group" style={{ marginBottom: 0, minWidth: '220px' }}>
            <label className="form-label">Search</label>
            <input className="form-input" value={search} onChange={(e) => setSearch(e.target.value)} placeholder="Name or admission number" />
          </div>
        </div>
        {!studentData.amountsVisible && (
          <div style={{ color: 'var(--text-muted)', fontSize: '0.8125rem', marginBottom: '0.75rem' }}>
            Individual fee amounts are hidden for this account. Ask the Super Admin to enable "Sensitive data" if you need them.
          </div>
        )}
        <div className="table-container">
          <div className="table-responsive">
            <table className="table">
              <thead>
                <tr><th>Student Name</th><th>Class</th><th>Total</th><th>Paid</th><th>Outstanding</th><th>Status</th></tr>
              </thead>
              <tbody>
                {!studentsLoading && studentData.rows.map((s, idx) => (
                  <tr key={`${s.admissionNumber}-${idx}`}>
                    <td>{s.studentName}</td>
                    <td>{s.className}</td>
                    <td>{fmt(s.totalAmount)}</td>
                    <td>{fmt(s.paidAmount)}</td>
                    <td>{fmt(s.outstandingAmount)}</td>
                    <td><StatusBadge status={s.status} /></td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
          {!studentsLoading && studentData.rows.length === 0 && (
            <div className="empty-state"><div className="empty-state-title">No students found</div></div>
          )}
        </div>
      </section>

      {/* 5. Recent payments with payment type + date filter */}
      <section style={sectionStyle}>
        <h2 style={headingStyle}>Recent Payments</h2>
        <div style={{ display: 'flex', gap: '0.75rem', marginBottom: '1rem', flexWrap: 'wrap' }}>
          <div className="form-group" style={{ marginBottom: 0, minWidth: '160px' }}>
            <label className="form-label">Payment type</label>
            <select className="form-select" value={methodFilter} onChange={(e) => setMethodFilter(e.target.value)}>
              {methods.map((m) => <option key={m} value={m}>{m === 'All' ? 'All types' : m}</option>)}
            </select>
          </div>
          <div style={{ alignSelf: 'flex-end', color: 'var(--text-muted)', fontSize: '0.8125rem' }}>
            Uses the From / To dates above.
          </div>
        </div>
        <div className="table-container">
          <div className="table-responsive">
            <table className="table">
              <thead>
                <tr><th>Student</th><th>Class</th><th>Payment type</th><th>Date</th><th>Amount</th><th>Status</th></tr>
              </thead>
              <tbody>
                {shownPayments.map((p) => (
                  <tr key={p.id}>
                    <td>{p.studentName}</td>
                    <td>{p.className}</td>
                    <td>{p.paymentMethod || '-'}</td>
                    <td>{p.paymentDate}</td>
                    <td>{fmt(p.amountPaid)}</td>
                    <td>{p.status}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
          {shownPayments.length === 0 && <div className="empty-state"><div className="empty-state-title">No payments found</div></div>}
        </div>
      </section>
    </div>
  );
};
