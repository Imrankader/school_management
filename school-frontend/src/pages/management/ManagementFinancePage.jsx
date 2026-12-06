import React, { useEffect, useState } from 'react';
import { managementPortalService } from '../../services/managementPortalService';

const fmt = (n) => (n == null ? '-' : Number(n).toLocaleString('en-IN', { maximumFractionDigits: 2 }));

// Read-only Finance page (business-modules plan, Task 5): class billing summary (with
// outstanding) plus a recent-payments list with date-range filters.
export const ManagementFinancePage = () => {
  const [summary, setSummary] = useState([]);
  const [payments, setPayments] = useState([]);
  const [fromDate, setFromDate] = useState('');
  const [toDate, setToDate] = useState('');

  useEffect(() => {
    managementPortalService.getFinanceSummary()
      .then((res) => {
        if (res.success && res.data) setSummary(res.data);
      })
      .catch(() => {});
  }, []);

  useEffect(() => {
    let active = true;
    managementPortalService.getFinancePayments({ fromDate: fromDate || undefined, toDate: toDate || undefined })
      .then((res) => {
        if (active && res.success && res.data) setPayments(res.data);
      })
      .catch(() => {});
    return () => {
      active = false;
    };
  }, [fromDate, toDate]);

  return (
    <div>
      <section style={{ marginBottom: '1.5rem' }}>
        <h1 style={{ fontSize: '1.25rem', fontWeight: 700, color: 'var(--text-main)' }}>Finance</h1>
      </section>

      <h2 style={{ fontSize: '1rem', fontWeight: 650, color: 'var(--text-main)', marginBottom: '0.75rem' }}>Class Billing Summary</h2>
      <div className="table-container" style={{ marginBottom: '1.5rem' }}>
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

      <h2 style={{ fontSize: '1rem', fontWeight: 650, color: 'var(--text-main)', marginBottom: '0.75rem' }}>Recent Payments</h2>
      <div style={{ display: 'flex', gap: '0.75rem', marginBottom: '1rem' }}>
        <div className="form-group" style={{ marginBottom: 0 }}>
          <label className="form-label">From</label>
          <input type="date" className="form-input" value={fromDate} onChange={(e) => setFromDate(e.target.value)} />
        </div>
        <div className="form-group" style={{ marginBottom: 0 }}>
          <label className="form-label">To</label>
          <input type="date" className="form-input" value={toDate} onChange={(e) => setToDate(e.target.value)} />
        </div>
      </div>
      <div className="table-container">
        <div className="table-responsive">
          <table className="table">
            <thead>
              <tr><th>Student</th><th>Class</th><th>Amount</th><th>Date</th><th>Method</th><th>Status</th></tr>
            </thead>
            <tbody>
              {payments.map((p) => (
                <tr key={p.id}>
                  <td>{p.studentName}</td>
                  <td>{p.className}</td>
                  <td>{fmt(p.amountPaid)}</td>
                  <td>{p.paymentDate}</td>
                  <td>{p.paymentMethod}</td>
                  <td>{p.status}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
        {payments.length === 0 && <div className="empty-state"><div className="empty-state-title">No payments found</div></div>}
      </div>
    </div>
  );
};
