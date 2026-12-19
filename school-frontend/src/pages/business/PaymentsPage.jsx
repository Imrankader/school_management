import React, { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { Ban, Plus } from 'lucide-react';
import { businessService } from '../../services/businessService';
import { useToast } from '../../context/ToastContext';
import { Modal } from '../../components/common/Modal';
import { MonthPicker, useBusinessMonth } from '../../components/business/MonthPicker';
import { PageError, PageSkeleton } from '../../components/business/BusinessState';
import { PAYMENT_TYPE_LABEL, errorText } from '../../components/business/labels';
import { monthLabel, rupees } from '../../utils/money';

const todayInIndia = () => new Date().toLocaleDateString('en-CA', { timeZone: 'Asia/Kolkata' });
const METHODS = ['UPI', 'Bank transfer', 'Cash', 'Cheque', 'Other'];
const EMPTY_FORM = () => ({ schoolId: '', amount: '', type: 'SUBSCRIPTION', paidOn: todayInIndia(), method: 'UPI', note: '' });

/** First day of the financial year (April) that the month falls in, as yyyy-MM-dd. */
const financialYearStart = (month) => {
  const [y, m] = month.split('-').map(Number);
  return `${m >= 4 ? y : y - 1}-04-01`;
};

const lastDayOfMonth = (month) => {
  const [y, m] = month.split('-').map(Number);
  return `${month}-${String(new Date(y, m, 0).getDate()).padStart(2, '0')}`;
};

// Owner Payments page: money received from schools. Payments are never deleted, only voided with a reason.
export const PaymentsPage = () => {
  const [month, setMonth] = useBusinessMonth();
  const { addToast } = useToast();
  const [state, setState] = useState({ status: 'loading', payments: [], schools: null, error: '' });
  const latest = useRef(0);

  const [form, setForm] = useState(EMPTY_FORM);
  const [adding, setAdding] = useState(false);
  const [filterSchool, setFilterSchool] = useState('');
  const [fromDate, setFromDate] = useState('');
  const [toDate, setToDate] = useState('');

  const [voiding, setVoiding] = useState(null);
  const [reason, setReason] = useState('');
  const [voidBusy, setVoidBusy] = useState(false);

  const load = useCallback(async () => {
    const mine = ++latest.current;
    setState((s) => ({ ...s, status: 'loading', error: '' }));
    try {
      const [paymentsRes, schoolsRes] = await Promise.all([businessService.getPayments(), businessService.getSchools(month)]);
      if (mine !== latest.current) return;
      if (paymentsRes.success && schoolsRes.success) {
        setState({ status: 'ready', payments: paymentsRes.data || [], schools: schoolsRes.data, error: '' });
      } else {
        setState({ status: 'error', payments: [], schools: null, error: paymentsRes.message || schoolsRes.message || 'The server sent no figures.' });
      }
    } catch (err) {
      if (mine !== latest.current) return;
      setState({ status: 'error', payments: [], schools: null, error: errorText(err, 'Check your connection and try again.') });
    }
  }, [month]);

  useEffect(() => { load(); }, [load]);

  // Schools a payment can be recorded for: the ones that exist, plus deleted schools that still have a contract.
  const payers = useMemo(() => {
    const list = (state.schools?.schools || []).map((s) => ({ id: s.id, name: s.name }));
    (state.schools?.deletedContracts || []).forEach((d) => list.push({ id: d.contract.schoolId, name: `${d.contract.schoolName} (deleted)` }));
    return list;
  }, [state.schools]);

  const totals = useMemo(() => {
    const live = state.payments.filter((p) => !p.voidedAt);
    const inRange = (p, from, to) => p.paidOn >= from && p.paidOn <= to;
    const monthStart = `${month}-01`;
    const monthEnd = lastDayOfMonth(month);
    const received = live.filter((p) => inRange(p, monthStart, monthEnd)).reduce((a, p) => a + Number(p.amount), 0);
    const year = live.filter((p) => inRange(p, financialYearStart(month), monthEnd)).reduce((a, p) => a + Number(p.amount), 0);
    const owed = [
      ...(state.schools?.schools || []).map((s) => s.balance),
      ...(state.schools?.deletedContracts || []).map((d) => d.balance),
    ].filter((b) => b !== null && b !== undefined && Number(b) > 0).reduce((a, b) => a + Number(b), 0);
    return { received, year, owed };
  }, [state.payments, state.schools, month]);

  const shown = useMemo(() => state.payments.filter((p) => (
    (!filterSchool || String(p.schoolId) === filterSchool)
    && (!fromDate || p.paidOn >= fromDate)
    && (!toDate || p.paidOn <= toDate)
  )), [state.payments, filterSchool, fromDate, toDate]);

  const owing = useMemo(() => [
    ...(state.schools?.schools || []).filter((s) => s.contract).map((s) => ({ id: s.id, name: s.name, balance: s.balance })),
    ...(state.schools?.deletedContracts || []).map((d) => ({ id: d.contract.schoolId, name: `${d.contract.schoolName} (deleted)`, balance: d.balance })),
  ], [state.schools]);

  const add = async (e) => {
    e.preventDefault();
    if (!form.schoolId) {
      addToast('Choose the school that paid.', 'warning');
      return;
    }
    if (!(Number(form.amount) > 0)) {
      addToast('Enter the amount, above zero.', 'warning');
      return;
    }
    setAdding(true);
    try {
      const res = await businessService.addPayment({
        schoolId: Number(form.schoolId),
        amount: Number(form.amount),
        type: form.type,
        paidOn: form.paidOn,
        method: form.method,
        note: form.note.trim() || null,
      });
      if (res.success === false) throw new Error(res.message);
      addToast('The payment was saved.', 'success');
      setForm({ ...EMPTY_FORM(), schoolId: form.schoolId });
      load();
    } catch (err) {
      addToast(errorText(err, err.message || 'The payment could not be saved.'), 'error');
    } finally {
      setAdding(false);
    }
  };

  const confirmVoid = async (e) => {
    e.preventDefault();
    if (!reason.trim()) {
      addToast('Write the reason for voiding this payment.', 'warning');
      return;
    }
    setVoidBusy(true);
    try {
      const res = await businessService.voidPayment(voiding.id, reason.trim());
      if (res.success === false) throw new Error(res.message);
      addToast('The payment was voided.', 'success');
      setVoiding(null);
      setReason('');
      load();
    } catch (err) {
      addToast(errorText(err, err.message || 'The payment could not be voided.'), 'error');
    } finally {
      setVoidBusy(false);
    }
  };

  const header = (
    <div className="page-header" style={{ marginBottom: '1.25rem' }}>
      <div>
        <h1 className="page-title">Payments</h1>
        <p className="page-subtitle">Money received from schools</p>
      </div>
      <MonthPicker month={month} onChange={setMonth} />
    </div>
  );

  if (state.status === 'loading' && !state.schools) return <div>{header}<PageSkeleton cards={3} /></div>;
  if (state.status === 'error') return <div>{header}<PageError message={state.error} onRetry={load} /></div>;

  return (
    <div style={{ opacity: state.status === 'loading' ? 0.6 : 1 }}>
      {header}

      <div className="stat-grid">
        <div className="stat-card"><div><div className="stat-label">Received in {monthLabel(month)}</div><div className="stat-value">{rupees(totals.received)}</div></div></div>
        <div className="stat-card"><div><div className="stat-label">This financial year</div><div className="stat-value">{rupees(totals.year)}</div><div className="stat-subtext">April to {monthLabel(month)}</div></div></div>
        <div className="stat-card"><div><div className="stat-label">Still to be paid</div><div className="stat-value" style={{ color: totals.owed > 0 ? 'var(--danger)' : undefined }}>{rupees(totals.owed)}</div><div className="stat-subtext">By schools with an agreed price</div></div></div>
      </div>

      <section className="card" style={{ padding: '1rem 1.1rem', marginBottom: '1.25rem' }}>
        <h2 style={{ fontSize: '1rem', fontWeight: 700, marginBottom: '0.75rem' }}>Add a payment</h2>
        {payers.length === 0 ? (
          <p style={{ color: 'var(--text-muted)', fontSize: '0.875rem', margin: 0 }}>There are no schools yet. Add a school as Super Admin first.</p>
        ) : (
          <form onSubmit={add} style={{ display: 'grid', gap: '0.75rem', gridTemplateColumns: 'repeat(auto-fit, minmax(11rem, 1fr))', alignItems: 'end' }}>
            <div className="form-group" style={{ marginBottom: 0 }}>
              <label className="form-label" htmlFor="p-school">School</label>
              <select id="p-school" className="form-select" value={form.schoolId} onChange={(e) => setForm({ ...form, schoolId: e.target.value })}>
                <option value="">Choose a school</option>
                {payers.map((s) => <option key={s.id} value={s.id}>{s.name}</option>)}
              </select>
            </div>
            <div className="form-group" style={{ marginBottom: 0 }}>
              <label className="form-label" htmlFor="p-amount">Amount (₹)</label>
              <input id="p-amount" type="number" min="0.01" step="0.01" className="form-input" value={form.amount} onChange={(e) => setForm({ ...form, amount: e.target.value })} />
            </div>
            <div className="form-group" style={{ marginBottom: 0 }}>
              <label className="form-label" htmlFor="p-type">Type</label>
              <select id="p-type" className="form-select" value={form.type} onChange={(e) => setForm({ ...form, type: e.target.value })}>
                {Object.entries(PAYMENT_TYPE_LABEL).map(([value, label]) => <option key={value} value={value}>{label}</option>)}
              </select>
            </div>
            <div className="form-group" style={{ marginBottom: 0 }}>
              <label className="form-label" htmlFor="p-date">Received on</label>
              <input id="p-date" type="date" className="form-input" value={form.paidOn} onChange={(e) => setForm({ ...form, paidOn: e.target.value })} />
            </div>
            <div className="form-group" style={{ marginBottom: 0 }}>
              <label className="form-label" htmlFor="p-method">How</label>
              <select id="p-method" className="form-select" value={form.method} onChange={(e) => setForm({ ...form, method: e.target.value })}>
                {METHODS.map((m) => <option key={m} value={m}>{m}</option>)}
              </select>
            </div>
            <div className="form-group" style={{ marginBottom: 0 }}>
              <label className="form-label" htmlFor="p-note">Note (optional)</label>
              <input id="p-note" type="text" className="form-input" maxLength={500} value={form.note} onChange={(e) => setForm({ ...form, note: e.target.value })} />
            </div>
            <div>
              <button type="submit" className="btn btn-primary" disabled={adding}><Plus size={15} /> {adding ? 'Saving...' : 'Add payment'}</button>
            </div>
          </form>
        )}
      </section>

      {owing.length > 0 && (
        <section style={{ marginBottom: '1.25rem' }}>
          <h2 style={{ fontSize: '1rem', fontWeight: 700, marginBottom: '0.6rem' }}>What each school still has to pay</h2>
          <div className="table-container">
            <div className="table-responsive">
              <table className="table">
                <thead><tr><th>School</th><th style={{ textAlign: 'right' }}>Balance</th></tr></thead>
                <tbody>
                  {owing.map((s) => {
                    const b = Number(s.balance);
                    return (
                      <tr key={s.id}>
                        <td style={{ fontWeight: 600 }}>{s.name}</td>
                        <td style={{ textAlign: 'right', color: b > 0 ? 'var(--danger)' : undefined }}>
                          {s.balance === null || s.balance === undefined ? '–' : b > 0 ? `${rupees(b)} due` : b < 0 ? `${rupees(-b)} ahead` : 'Paid up'}
                        </td>
                      </tr>
                    );
                  })}
                </tbody>
              </table>
            </div>
          </div>
        </section>
      )}

      <section>
        <h2 style={{ fontSize: '1rem', fontWeight: 700, marginBottom: '0.6rem' }}>All payments</h2>
        <div className="card" style={{ padding: '0.75rem 1rem', marginBottom: '0.75rem', display: 'grid', gap: '0.75rem', gridTemplateColumns: 'repeat(auto-fit, minmax(11rem, 1fr))' }}>
          <div className="form-group" style={{ marginBottom: 0 }}>
            <label className="form-label" htmlFor="f-school">School</label>
            <select id="f-school" className="form-select" value={filterSchool} onChange={(e) => setFilterSchool(e.target.value)}>
              <option value="">All schools</option>
              {payers.map((s) => <option key={s.id} value={s.id}>{s.name}</option>)}
            </select>
          </div>
          <div className="form-group" style={{ marginBottom: 0 }}>
            <label className="form-label" htmlFor="f-from">From</label>
            <input id="f-from" type="date" className="form-input" value={fromDate} onChange={(e) => setFromDate(e.target.value)} />
          </div>
          <div className="form-group" style={{ marginBottom: 0 }}>
            <label className="form-label" htmlFor="f-to">To</label>
            <input id="f-to" type="date" className="form-input" value={toDate} onChange={(e) => setToDate(e.target.value)} />
          </div>
        </div>
        <div className="table-container">
          <div className="table-responsive">
            <table className="table">
              <thead>
                <tr><th>Date</th><th>School</th><th>Type</th><th style={{ textAlign: 'right' }}>Amount</th><th>How</th><th>Note</th><th aria-label="Actions" /></tr>
              </thead>
              <tbody>
                {shown.length === 0 ? (
                  <tr><td colSpan="7" style={{ textAlign: 'center', color: 'var(--text-muted)', padding: '2.5rem' }}>
                    {state.payments.length === 0 ? 'No payment has been entered yet. Add the first one above.' : 'No payment matches this filter.'}
                  </td></tr>
                ) : shown.map((p) => {
                  const voided = !!p.voidedAt;
                  return (
                    <tr key={p.id} style={voided ? { color: 'var(--text-muted)', background: 'var(--bg-subtle, #f8fafc)' } : undefined}>
                      <td>{p.paidOn}</td>
                      <td style={{ fontWeight: 600 }}>{p.schoolName}</td>
                      <td>{PAYMENT_TYPE_LABEL[p.type] || p.type}</td>
                      <td style={{ textAlign: 'right', textDecoration: voided ? 'line-through' : undefined }}>{rupees(p.amount)}</td>
                      <td>{p.method || '–'}</td>
                      <td>
                        {p.note || ''}
                        {voided && <div style={{ fontSize: '0.75rem' }}><span className="badge badge-secondary">Voided</span> {p.voidReason}</div>}
                      </td>
                      <td style={{ textAlign: 'right' }}>
                        {!voided && (
                          <button type="button" className="btn btn-secondary btn-sm" onClick={() => { setVoiding(p); setReason(''); }}>
                            <Ban size={13} /> Void
                          </button>
                        )}
                      </td>
                    </tr>
                  );
                })}
              </tbody>
            </table>
          </div>
        </div>
      </section>

      <Modal
        isOpen={!!voiding}
        onClose={() => setVoiding(null)}
        title="Void this payment"
        icon={Ban}
        footer={(
          <>
            <button type="button" className="btn btn-secondary" onClick={() => setVoiding(null)}>Cancel</button>
            <button type="submit" form="voidForm" className="btn btn-primary" disabled={voidBusy}>{voidBusy ? 'Saving...' : 'Void payment'}</button>
          </>
        )}
      >
        {voiding && (
          <form id="voidForm" onSubmit={confirmVoid}>
            <p style={{ fontSize: '0.875rem', color: 'var(--text-muted)', marginTop: 0 }}>
              {voiding.schoolName}: {rupees(voiding.amount)} on {voiding.paidOn}. A voided payment stays in the list but is no longer counted.
            </p>
            <div className="form-group">
              <label className="form-label" htmlFor="v-reason">Reason</label>
              <input id="v-reason" type="text" className="form-input" required maxLength={500} value={reason} onChange={(e) => setReason(e.target.value)} />
            </div>
          </form>
        )}
      </Modal>
    </div>
  );
};
