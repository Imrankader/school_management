import React, { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { useLocation } from 'react-router-dom';
import { ArrowRightLeft, Pencil, Plus, ReceiptText, RefreshCw, Trash2 } from 'lucide-react';
import { businessService } from '../../services/businessService';
import { useToast } from '../../context/ToastContext';
import { Modal } from '../../components/common/Modal';
import { MonthPicker, useBusinessMonth } from '../../components/business/MonthPicker';
import { PageError, PageSkeleton } from '../../components/business/BusinessState';
import { CATEGORY_LABEL, errorText } from '../../components/business/labels';
import { monthLabel, rupees } from '../../utils/money';
import { monthlyEquivalent, oracleMonthly } from '../../utils/oracleEstimate';

const todayInIndia = () => new Date().toLocaleDateString('en-CA', { timeZone: 'Asia/Kolkata' });
const CYCLE_LABEL = { MONTHLY: 'Every month', YEARLY: 'Every year', ONE_TIME: 'Once' };
const MODE_LABEL = { MANUAL: 'I type the amount', ORACLE: 'Oracle price list' };

const lastDay = (month) => {
  const [y, m] = month.split('-').map(Number);
  return `${month}-${String(new Date(y, m, 0).getDate()).padStart(2, '0')}`;
};

/** Is the cost running in the month? (a one-time cost only in the month it starts) */
const activeIn = (c, month) => {
  if (c.calcMode !== 'ORACLE' && c.billingCycle === 'ONE_TIME') return c.startDate.slice(0, 7) === month;
  return c.startDate <= lastDay(month) && (!c.endDate || c.endDate >= `${month}-01`);
};

const EMPTY_COST = () => ({
  name: '', category: 'SERVER', provider: '', calcMode: 'MANUAL', amount: '', currency: 'INR', billingCycle: 'MONTHLY',
  startDate: todayInIndia(), endDate: '', coveredByCredits: false, note: '',
  ocpus: '2', memoryGb: '12', diskGb: '50', vpu: '10', freeAllowance: false,
});

const costToForm = (c) => ({
  name: c.name, category: c.category, provider: c.provider || '', calcMode: c.calcMode, amount: String(c.amount ?? ''),
  currency: c.currency, billingCycle: c.billingCycle, startDate: c.startDate, endDate: c.endDate || '',
  coveredByCredits: !!c.coveredByCredits, note: c.note || '',
  ocpus: String(c.oracle?.ocpus ?? '2'), memoryGb: String(c.oracle?.memoryGb ?? '12'), diskGb: String(c.oracle?.diskGb ?? '50'),
  vpu: String(c.oracle?.vpu ?? '10'), freeAllowance: !!c.oracle?.freeAllowance,
});

const formToBody = (f) => ({
  name: f.name.trim(),
  category: f.category,
  provider: f.provider.trim() || null,
  calcMode: f.calcMode,
  amount: f.calcMode === 'ORACLE' ? 0 : Number(f.amount),
  currency: f.calcMode === 'ORACLE' ? 'INR' : f.currency,
  billingCycle: f.calcMode === 'ORACLE' ? 'MONTHLY' : f.billingCycle,
  startDate: f.startDate,
  endDate: f.endDate || null,
  coveredByCredits: f.coveredByCredits,
  note: f.note.trim() || null,
  oracle: f.calcMode === 'ORACLE'
    ? { ocpus: Number(f.ocpus), memoryGb: Number(f.memoryGb), diskGb: Number(f.diskGb), vpu: Number(f.vpu), freeAllowance: f.freeAllowance }
    : null,
});

const SETTING_FIELDS = [
  { key: 'usdInrRate', label: 'Rupees for one US dollar', step: '0.01' },
  { key: 'targetMarginPercent', label: 'Profit you want on each school (%)', step: '1' },
  { key: 'oracleFreeOcpuHours', label: 'Oracle free OCPU hours a month', step: '1' },
  { key: 'oracleFreeGbHours', label: 'Oracle free memory GB-hours a month', step: '1' },
  { key: 'oracleFreeDiskGb', label: 'Oracle free disk (GB)', step: '1' },
  { key: 'schoolsPerServer', label: 'Schools one server can carry (your assumption, not measured)', step: '1' },
  { key: 'supportCostPerSchoolMonth', label: 'Support cost per school a month (₹)', step: '1' },
];

// Owner Costs page: what the business pays, month by month, real bills over estimates, the Oracle move,
// the price list and the settings every calculation uses.
export const CostsPage = () => {
  const [month, setMonth] = useBusinessMonth();
  const { addToast } = useToast();
  const location = useLocation();
  const settingsRef = useRef(null);
  const [state, setState] = useState({ status: 'loading', data: null, plans: [], settings: null, error: '' });
  const latest = useRef(0);

  const [costDialog, setCostDialog] = useState(null); // { id|null }
  const [costForm, setCostForm] = useState(EMPTY_COST);
  const [billDialog, setBillDialog] = useState(null); // { cost, bill|null }
  const [billForm, setBillForm] = useState({ amount: '', currency: 'INR', note: '' });
  const [moveOpen, setMoveOpen] = useState(false);
  const [move, setMove] = useState(null);
  const [busy, setBusy] = useState(false);
  const [plansDraft, setPlansDraft] = useState([]);
  const [settingsDraft, setSettingsDraft] = useState(null);
  const [refreshing, setRefreshing] = useState(false);
  const [refreshMessage, setRefreshMessage] = useState('');

  const load = useCallback(async () => {
    const mine = ++latest.current;
    setState((s) => ({ ...s, status: 'loading', error: '' }));
    try {
      const [costs, plans, settings] = await Promise.all([businessService.getCosts(month), businessService.getPlans(), businessService.getSettings()]);
      if (mine !== latest.current) return;
      if (costs.success && plans.success && settings.success) {
        setState({ status: 'ready', data: costs.data, plans: plans.data || [], settings: settings.data, error: '' });
        setPlansDraft((plans.data || []).map((p) => ({ ...p })));
        setSettingsDraft(Object.fromEntries(Object.entries(settings.data).map(([k, v]) => [k, String(v)])));
      } else {
        setState({ status: 'error', data: null, plans: [], settings: null, error: costs.message || plans.message || settings.message || 'The server sent no figures.' });
      }
    } catch (err) {
      if (mine !== latest.current) return;
      setState({ status: 'error', data: null, plans: [], settings: null, error: errorText(err, 'Check your connection and try again.') });
    }
  }, [month]);

  useEffect(() => { load(); }, [load]);

  useEffect(() => {
    if (state.status === 'ready' && location.hash === '#settings' && settingsRef.current) {
      settingsRef.current.scrollIntoView({ behavior: 'smooth', block: 'start' });
    }
  }, [state.status, location.hash]);

  const costs = state.data?.costs || [];
  const bills = state.data?.bills || [];
  const prices = state.data?.oraclePrices;

  // ---- add / edit cost
  const openAdd = () => { setCostForm(EMPTY_COST()); setCostDialog({ id: null }); };
  const openEdit = (c) => { setCostForm(costToForm(c)); setCostDialog({ id: c.id }); };

  const saveCost = async (e) => {
    e.preventDefault();
    if (!costForm.name.trim()) { addToast('Give the cost a name.', 'warning'); return; }
    if (costForm.calcMode === 'MANUAL' && costForm.amount === '') { addToast('Enter the amount.', 'warning'); return; }
    setBusy(true);
    try {
      const body = formToBody(costForm);
      const res = costDialog.id ? await businessService.updateCost(costDialog.id, body) : await businessService.addCost(body);
      if (res.success === false) throw new Error(res.message);
      addToast('The cost was saved.', 'success');
      setCostDialog(null);
      load();
    } catch (err) {
      addToast(errorText(err, err.message || 'The cost could not be saved.'), 'error');
    } finally {
      setBusy(false);
    }
  };

  // ---- real bill
  const openBill = (c) => {
    const bill = bills.find((b) => b.costId === c.id && b.month === month) || null;
    setBillDialog({ cost: c, bill });
    setBillForm(bill ? { amount: String(bill.amount), currency: bill.currency, note: bill.note || '' } : { amount: '', currency: c.currency || 'INR', note: '' });
  };

  const saveBill = async (e) => {
    e.preventDefault();
    if (billForm.amount === '' || Number(billForm.amount) < 0) { addToast('Enter the amount on the bill.', 'warning'); return; }
    setBusy(true);
    try {
      const res = await businessService.saveBill(billDialog.cost.id, month, { amount: Number(billForm.amount), currency: billForm.currency, note: billForm.note.trim() || null });
      if (res.success === false) throw new Error(res.message);
      addToast('The real bill was saved.', 'success');
      setBillDialog(null);
      load();
    } catch (err) {
      addToast(errorText(err, err.message || 'The bill could not be saved.'), 'error');
    } finally {
      setBusy(false);
    }
  };

  const removeBill = async () => {
    setBusy(true);
    try {
      const res = await businessService.deleteBill(billDialog.cost.id, month);
      if (res.success === false) throw new Error(res.message);
      addToast('The real bill was removed. The estimate is used again.', 'success');
      setBillDialog(null);
      load();
    } catch (err) {
      addToast(errorText(err, err.message || 'The bill could not be removed.'), 'error');
    } finally {
      setBusy(false);
    }
  };

  // ---- move to Oracle
  const openMove = () => {
    setMove({ date: todayInIndia(), ocpus: '2', memoryGb: '12', diskGb: '50', vpu: '10', freeAllowance: true, end: {} });
    setMoveOpen(true);
  };

  const movable = useMemo(() => (move ? costs.filter((c) => c.calcMode !== 'ORACLE' && (!c.endDate || c.endDate >= move.date) && c.startDate < move.date) : []), [costs, move]);

  const moveNumbers = useMemo(() => {
    if (!move || !prices || !state.settings) return null;
    const chosen = movable.filter((c) => move.end[c.id]);
    const before = chosen.reduce((a, c) => a + monthlyEquivalent(c, prices, state.settings), 0);
    const after = oracleMonthly({ ocpus: move.ocpus, memoryGb: move.memoryGb, diskGb: move.diskGb, vpu: move.vpu, freeAllowance: move.freeAllowance }, prices, state.settings);
    return { before, after };
  }, [move, movable, prices, state.settings]);

  const doMove = async (e) => {
    e.preventDefault();
    setBusy(true);
    try {
      const res = await businessService.moveToOracle({
        date: move.date, ocpus: Number(move.ocpus), memoryGb: Number(move.memoryGb), diskGb: Number(move.diskGb), vpu: Number(move.vpu),
        freeAllowance: move.freeAllowance, endCostIds: movable.filter((c) => move.end[c.id]).map((c) => c.id),
      });
      if (res.success === false) throw new Error(res.message);
      addToast('The Oracle server was added and the chosen costs end the day before.', 'success');
      setMoveOpen(false);
      load();
    } catch (err) {
      addToast(errorText(err, err.message || 'The move could not be saved.'), 'error');
    } finally {
      setBusy(false);
    }
  };

  // ---- prices, plans, settings
  const refreshPrices = async () => {
    setRefreshing(true);
    setRefreshMessage('');
    try {
      const res = await businessService.refreshOraclePrices();
      setRefreshMessage(res.data?.message || '');
      addToast(res.data?.updated ? 'The Oracle prices were updated.' : 'The prices could not be updated. The old prices stay in use.', res.data?.updated ? 'success' : 'warning');
      load();
    } catch (err) {
      addToast(errorText(err, 'The prices could not be refreshed.'), 'error');
    } finally {
      setRefreshing(false);
    }
  };

  const savePlans = async () => {
    setBusy(true);
    try {
      const res = await businessService.savePlans(plansDraft.map((p) => ({
        name: p.name, minStudents: Number(p.minStudents), maxStudents: p.maxStudents === '' || p.maxStudents === null ? null : Number(p.maxStudents),
        annualPrice: Number(p.annualPrice), extraPerStudent: Number(p.extraPerStudent || 0), setupFee: Number(p.setupFee || 0),
      })));
      if (res.success === false) throw new Error(res.message);
      addToast('The price list was saved.', 'success');
      load();
    } catch (err) {
      addToast(errorText(err, err.message || 'The price list could not be saved.'), 'error');
    } finally {
      setBusy(false);
    }
  };

  const saveSettings = async (e) => {
    e.preventDefault();
    setBusy(true);
    try {
      const body = Object.fromEntries(SETTING_FIELDS.map((f) => [f.key, Number(settingsDraft[f.key])]));
      const res = await businessService.saveSettings(body);
      if (res.success === false) throw new Error(res.message);
      addToast('The settings were saved.', 'success');
      load();
    } catch (err) {
      addToast(errorText(err, err.message || 'The settings could not be saved.'), 'error');
    } finally {
      setBusy(false);
    }
  };

  const updatePlan = (index, key, value) => setPlansDraft((list) => list.map((p, i) => (i === index ? { ...p, [key]: value } : p)));

  const header = (
    <div className="page-header" style={{ marginBottom: '1.25rem' }}>
      <div>
        <h1 className="page-title">Costs</h1>
        <p className="page-subtitle">{monthLabel(month)}</p>
      </div>
      <MonthPicker month={month} onChange={setMonth} />
    </div>
  );

  if (state.status === 'loading' && !state.data) return <div>{header}<PageSkeleton cards={2} /></div>;
  if (state.status === 'error') return <div>{header}<PageError message={state.error} onRetry={load} /></div>;

  const isOracle = costForm.calcMode === 'ORACLE';

  return (
    <div style={{ opacity: state.status === 'loading' ? 0.6 : 1 }}>
      {header}

      <section style={{ marginBottom: '1.5rem' }}>
        <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', gap: '0.5rem', flexWrap: 'wrap', marginBottom: '0.6rem' }}>
          <h2 style={{ fontSize: '1rem', fontWeight: 700, margin: 0 }}>What you pay for</h2>
          <div style={{ display: 'flex', gap: '0.5rem', flexWrap: 'wrap' }}>
            <button type="button" className="btn btn-secondary btn-sm" onClick={openMove} disabled={costs.length === 0}><ArrowRightLeft size={14} /> Move to Oracle</button>
            <button type="button" className="btn btn-primary btn-sm" onClick={openAdd}><Plus size={14} /> Add cost</button>
          </div>
        </div>
        {costs.length === 0 ? (
          <div className="card" style={{ padding: '1.25rem', color: 'var(--text-muted)', fontSize: '0.875rem' }}>
            Add what you pay for the server, the database and the domain. The profit is only real when all costs are here.
          </div>
        ) : (
          <div className="table-container">
            <div className="table-responsive">
              <table className="table">
                <thead>
                  <tr><th>Cost</th><th>Category</th><th>How it is paid</th><th>From</th><th>To</th><th style={{ textAlign: 'right' }}>{monthLabel(month)}</th><th aria-label="Actions" /></tr>
                </thead>
                <tbody>
                  {costs.map((c) => {
                    const active = activeIn(c, month);
                    return (
                      <tr key={c.id}>
                        <td style={{ fontWeight: 600 }}>
                          {c.name}
                          {c.provider && <span style={{ color: 'var(--text-muted)', fontWeight: 400 }}> · {c.provider}</span>}
                          {c.coveredByCredits && <span className="badge badge-secondary" style={{ marginLeft: '0.4rem' }}>Free credits</span>}
                        </td>
                        <td>{CATEGORY_LABEL[c.category] || c.category}</td>
                        <td>
                          {c.calcMode === 'ORACLE'
                            ? `Oracle price list (${c.oracle?.ocpus} OCPU, ${c.oracle?.memoryGb} GB, ${c.oracle?.diskGb} GB)`
                            : `${c.currency === 'USD' ? `$${Number(c.amount).toLocaleString('en-US')} (US dollars)` : rupees(c.amount)}, ${(CYCLE_LABEL[c.billingCycle] || '').toLowerCase()}`}
                        </td>
                        <td>{c.startDate}</td>
                        <td>{c.endDate || '–'}</td>
                        <td style={{ textAlign: 'right' }}>
                          {active || c.realBill ? (
                            <>
                              {rupees(c.monthAmount)}
                              <div><span className={`badge ${c.realBill ? 'badge-success' : 'badge-secondary'}`}>{c.realBill ? 'real bill' : 'estimate'}</span></div>
                            </>
                          ) : '–'}
                        </td>
                        <td style={{ textAlign: 'right' }}>
                          <div style={{ display: 'flex', justifyContent: 'flex-end', gap: '0.4rem', flexWrap: 'wrap' }}>
                            <button type="button" className="btn btn-secondary btn-sm" onClick={() => openBill(c)}><ReceiptText size={13} /> Enter real bill</button>
                            <button type="button" className="btn btn-secondary btn-sm" onClick={() => openEdit(c)}><Pencil size={13} /> Edit</button>
                          </div>
                        </td>
                      </tr>
                    );
                  })}
                </tbody>
                <tfoot>
                  <tr><td colSpan="5" style={{ fontWeight: 700 }}>Total for {monthLabel(month)}</td><td style={{ textAlign: 'right', fontWeight: 700 }}>{rupees(state.data.total)}</td><td /></tr>
                </tfoot>
              </table>
            </div>
          </div>
        )}
      </section>

      <section className="card" style={{ padding: '1rem 1.1rem', marginBottom: '1.5rem' }}>
        <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', gap: '0.5rem', flexWrap: 'wrap', marginBottom: '0.5rem' }}>
          <h2 style={{ fontSize: '1rem', fontWeight: 700, margin: 0 }}>Oracle prices</h2>
          <button type="button" className="btn btn-secondary btn-sm" onClick={refreshPrices} disabled={refreshing}>
            <RefreshCw size={13} /> {refreshing ? 'Reading...' : 'Refresh prices'}
          </button>
        </div>
        {prices && (
          <>
            <p style={{ color: 'var(--text-muted)', fontSize: '0.8125rem', margin: '0 0 0.6rem' }}>
              In rupees, from Oracle's price list{prices.fetchedAt ? `, as of ${prices.fetchedAt.slice(0, 10)}` : ''}.
            </p>
            <div className="table-responsive">
              <table className="table">
                <tbody>
                  <tr><td>One OCPU for one hour</td><td style={{ textAlign: 'right' }}>{rupees(prices.ocpuHour)}</td></tr>
                  <tr><td>One GB of memory for one hour</td><td style={{ textAlign: 'right' }}>{rupees(prices.gbHour)}</td></tr>
                  <tr><td>One GB of disk for one month</td><td style={{ textAlign: 'right' }}>{rupees(prices.diskGbMonth)}</td></tr>
                  <tr><td>One disk performance unit for one month</td><td style={{ textAlign: 'right' }}>{rupees(prices.perfUnitMonth)}</td></tr>
                </tbody>
              </table>
            </div>
          </>
        )}
        {refreshMessage && <p role="status" style={{ fontSize: '0.8125rem', margin: '0.6rem 0 0', color: 'var(--text-main)' }}>{refreshMessage}</p>}
      </section>

      <section className="card" style={{ padding: '1rem 1.1rem', marginBottom: '1.5rem' }}>
        <h2 style={{ fontSize: '1rem', fontWeight: 700, marginBottom: '0.15rem' }}>Price list</h2>
        <p style={{ color: 'var(--text-muted)', fontSize: '0.8125rem', margin: '0 0 0.6rem' }}>
          The yearly price by number of students. Leave "Up to" empty on the last plan. The plans must follow each other with no gap.
        </p>
        <div className="table-responsive">
          <table className="table">
            <thead><tr><th>Plan</th><th>From students</th><th>Up to</th><th>Per year (₹)</th><th>Each extra student (₹)</th><th>Setup fee (₹)</th><th aria-label="Remove" /></tr></thead>
            <tbody>
              {plansDraft.map((p, i) => (
                <tr key={p.id ?? `new-${i}`}>
                  <td><input className="form-input" aria-label="Plan name" value={p.name} onChange={(e) => updatePlan(i, 'name', e.target.value)} /></td>
                  <td><input className="form-input" type="number" min="0" aria-label="From students" value={p.minStudents} onChange={(e) => updatePlan(i, 'minStudents', e.target.value)} /></td>
                  <td><input className="form-input" type="number" min="0" aria-label="Up to students" value={p.maxStudents ?? ''} onChange={(e) => updatePlan(i, 'maxStudents', e.target.value)} /></td>
                  <td><input className="form-input" type="number" min="0" step="0.01" aria-label="Price per year" value={p.annualPrice} onChange={(e) => updatePlan(i, 'annualPrice', e.target.value)} /></td>
                  <td><input className="form-input" type="number" min="0" step="0.01" aria-label="Each extra student" value={p.extraPerStudent} onChange={(e) => updatePlan(i, 'extraPerStudent', e.target.value)} /></td>
                  <td><input className="form-input" type="number" min="0" step="0.01" aria-label="Setup fee" value={p.setupFee} onChange={(e) => updatePlan(i, 'setupFee', e.target.value)} /></td>
                  <td>
                    <button type="button" className="btn btn-secondary btn-sm" aria-label={`Remove plan ${p.name}`} onClick={() => setPlansDraft((list) => list.filter((_, j) => j !== i))}><Trash2 size={13} /></button>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
        <div style={{ display: 'flex', gap: '0.5rem', marginTop: '0.75rem', flexWrap: 'wrap' }}>
          <button type="button" className="btn btn-secondary btn-sm" onClick={() => setPlansDraft((list) => [...list, { name: '', minStudents: '', maxStudents: '', annualPrice: '', extraPerStudent: 0, setupFee: 0 }])}><Plus size={13} /> Add plan</button>
          <button type="button" className="btn btn-primary btn-sm" onClick={savePlans} disabled={busy}>Save price list</button>
        </div>
      </section>

      <section id="settings" ref={settingsRef} className="card" style={{ padding: '1rem 1.1rem', marginBottom: '1.5rem' }}>
        <h2 style={{ fontSize: '1rem', fontWeight: 700, marginBottom: '0.6rem' }}>Settings</h2>
        {settingsDraft && (
          <form onSubmit={saveSettings}>
            <div style={{ display: 'grid', gap: '0.75rem', gridTemplateColumns: 'repeat(auto-fit, minmax(15rem, 1fr))' }}>
              {SETTING_FIELDS.map((f) => (
                <div className="form-group" style={{ marginBottom: 0 }} key={f.key}>
                  <label className="form-label" htmlFor={`s-${f.key}`}>{f.label}</label>
                  <input id={`s-${f.key}`} type="number" step={f.step} className="form-input" value={settingsDraft[f.key] ?? ''}
                    onChange={(e) => setSettingsDraft({ ...settingsDraft, [f.key]: e.target.value })} />
                </div>
              ))}
            </div>
            <button type="submit" className="btn btn-primary btn-sm" style={{ marginTop: '0.75rem' }} disabled={busy}>Save settings</button>
          </form>
        )}
      </section>

      {/* add / edit cost */}
      <Modal isOpen={!!costDialog} onClose={() => setCostDialog(null)} title={costDialog?.id ? 'Edit cost' : 'Add cost'} icon={ReceiptText}
        footer={(
          <>
            <button type="button" className="btn btn-secondary" onClick={() => setCostDialog(null)}>Cancel</button>
            <button type="submit" form="costForm" className="btn btn-primary" disabled={busy}>{busy ? 'Saving...' : 'Save'}</button>
          </>
        )}>
        {costDialog && (
          <form id="costForm" onSubmit={saveCost}>
            <div className="form-group">
              <label className="form-label" htmlFor="k-name">Name</label>
              <input id="k-name" className="form-input" required maxLength={120} value={costForm.name} onChange={(e) => setCostForm({ ...costForm, name: e.target.value })} placeholder="e.g. Server" />
            </div>
            <div className="form-group">
              <label className="form-label" htmlFor="k-cat">Category</label>
              <select id="k-cat" className="form-select" value={costForm.category} onChange={(e) => setCostForm({ ...costForm, category: e.target.value })}>
                {Object.entries(CATEGORY_LABEL).map(([v, l]) => <option key={v} value={v}>{l}</option>)}
              </select>
            </div>
            <div className="form-group">
              <label className="form-label" htmlFor="k-provider">Company (optional)</label>
              <input id="k-provider" className="form-input" maxLength={60} value={costForm.provider} onChange={(e) => setCostForm({ ...costForm, provider: e.target.value })} placeholder="e.g. AWS" />
            </div>
            <div className="form-group">
              <label className="form-label" htmlFor="k-mode">How is the amount worked out</label>
              <select id="k-mode" className="form-select" value={costForm.calcMode} onChange={(e) => setCostForm({ ...costForm, calcMode: e.target.value })}>
                {Object.entries(MODE_LABEL).map(([v, l]) => <option key={v} value={v}>{l}</option>)}
              </select>
            </div>
            {!isOracle && (
              <>
                <div className="form-group">
                  <label className="form-label" htmlFor="k-amount">Amount</label>
                  <div style={{ display: 'flex', gap: '0.5rem' }}>
                    <input id="k-amount" type="number" min="0" step="0.01" className="form-input" value={costForm.amount} onChange={(e) => setCostForm({ ...costForm, amount: e.target.value })} />
                    <select className="form-select" aria-label="Currency" style={{ maxWidth: '6rem' }} value={costForm.currency} onChange={(e) => setCostForm({ ...costForm, currency: e.target.value })}>
                      <option value="INR">₹ INR</option><option value="USD">$ USD</option>
                    </select>
                  </div>
                </div>
                <div className="form-group">
                  <label className="form-label" htmlFor="k-cycle">Paid</label>
                  <select id="k-cycle" className="form-select" value={costForm.billingCycle} onChange={(e) => setCostForm({ ...costForm, billingCycle: e.target.value })}>
                    {Object.entries(CYCLE_LABEL).map(([v, l]) => <option key={v} value={v}>{l}</option>)}
                  </select>
                </div>
              </>
            )}
            {isOracle && (
              <div className="card" style={{ padding: '0.75rem 0.9rem', marginBottom: '1rem' }}>
                <div style={{ display: 'grid', gap: '0.6rem', gridTemplateColumns: 'repeat(2, minmax(0, 1fr))' }}>
                  <div className="form-group" style={{ marginBottom: 0 }}><label className="form-label" htmlFor="o-ocpu">OCPUs</label>
                    <input id="o-ocpu" type="number" min="0.1" step="0.1" className="form-input" value={costForm.ocpus} onChange={(e) => setCostForm({ ...costForm, ocpus: e.target.value })} /></div>
                  <div className="form-group" style={{ marginBottom: 0 }}><label className="form-label" htmlFor="o-mem">Memory (GB)</label>
                    <input id="o-mem" type="number" min="0.1" step="0.1" className="form-input" value={costForm.memoryGb} onChange={(e) => setCostForm({ ...costForm, memoryGb: e.target.value })} /></div>
                  <div className="form-group" style={{ marginBottom: 0 }}><label className="form-label" htmlFor="o-disk">Disk (GB)</label>
                    <input id="o-disk" type="number" min="1" step="1" className="form-input" value={costForm.diskGb} onChange={(e) => setCostForm({ ...costForm, diskGb: e.target.value })} /></div>
                  <div className="form-group" style={{ marginBottom: 0 }}><label className="form-label" htmlFor="o-vpu">Disk performance (VPU)</label>
                    <input id="o-vpu" type="number" min="0" max="120" step="10" className="form-input" value={costForm.vpu} onChange={(e) => setCostForm({ ...costForm, vpu: e.target.value })} /></div>
                </div>
                <label style={{ display: 'flex', gap: '0.5rem', alignItems: 'center', marginTop: '0.7rem', fontSize: '0.875rem' }}>
                  <input type="checkbox" checked={costForm.freeAllowance} onChange={(e) => setCostForm({ ...costForm, freeAllowance: e.target.checked })} />
                  Use Oracle's free allowance (only one server at a time can)
                </label>
              </div>
            )}
            <div className="form-group">
              <label className="form-label" htmlFor="k-start">Starts on</label>
              <input id="k-start" type="date" className="form-input" required value={costForm.startDate} onChange={(e) => setCostForm({ ...costForm, startDate: e.target.value })} />
            </div>
            <div className="form-group">
              <label className="form-label" htmlFor="k-end">Ends on (leave empty if it has no end)</label>
              <input id="k-end" type="date" className="form-input" min={costForm.startDate || undefined} value={costForm.endDate} onChange={(e) => setCostForm({ ...costForm, endDate: e.target.value })} />
            </div>
            <label style={{ display: 'flex', gap: '0.5rem', alignItems: 'center', marginBottom: '1rem', fontSize: '0.875rem' }}>
              <input type="checkbox" checked={costForm.coveredByCredits} onChange={(e) => setCostForm({ ...costForm, coveredByCredits: e.target.checked })} />
              Free credits pay for this now
            </label>
            <div className="form-group">
              <label className="form-label" htmlFor="k-note">Note (optional)</label>
              <input id="k-note" className="form-input" maxLength={500} value={costForm.note} onChange={(e) => setCostForm({ ...costForm, note: e.target.value })} />
            </div>
          </form>
        )}
      </Modal>

      {/* real bill */}
      <Modal isOpen={!!billDialog} onClose={() => setBillDialog(null)} title={billDialog ? `Real bill: ${billDialog.cost.name}, ${monthLabel(month)}` : ''} icon={ReceiptText}
        footer={(
          <>
            {billDialog?.bill && <button type="button" className="btn btn-secondary" style={{ marginRight: 'auto' }} onClick={removeBill} disabled={busy}>Remove real bill</button>}
            <button type="button" className="btn btn-secondary" onClick={() => setBillDialog(null)}>Cancel</button>
            <button type="submit" form="billForm" className="btn btn-primary" disabled={busy}>{busy ? 'Saving...' : 'Save'}</button>
          </>
        )}>
        {billDialog && (
          <form id="billForm" onSubmit={saveBill}>
            <p style={{ fontSize: '0.875rem', color: 'var(--text-muted)', marginTop: 0 }}>The amount on the invoice replaces the estimate for this month.</p>
            <div className="form-group">
              <label className="form-label" htmlFor="b-amount">Amount on the bill</label>
              <div style={{ display: 'flex', gap: '0.5rem' }}>
                <input id="b-amount" type="number" min="0" step="0.01" className="form-input" required value={billForm.amount} onChange={(e) => setBillForm({ ...billForm, amount: e.target.value })} />
                <select className="form-select" aria-label="Currency" style={{ maxWidth: '6rem' }} value={billForm.currency} onChange={(e) => setBillForm({ ...billForm, currency: e.target.value })}>
                  <option value="INR">₹ INR</option><option value="USD">$ USD</option>
                </select>
              </div>
            </div>
            <div className="form-group">
              <label className="form-label" htmlFor="b-note">Note (optional)</label>
              <input id="b-note" className="form-input" maxLength={500} value={billForm.note} onChange={(e) => setBillForm({ ...billForm, note: e.target.value })} />
            </div>
          </form>
        )}
      </Modal>

      {/* move to Oracle */}
      <Modal isOpen={moveOpen} onClose={() => setMoveOpen(false)} title="Move to Oracle" icon={ArrowRightLeft}
        footer={(
          <>
            <button type="button" className="btn btn-secondary" onClick={() => setMoveOpen(false)}>Cancel</button>
            <button type="submit" form="moveForm" className="btn btn-primary" disabled={busy}>{busy ? 'Saving...' : 'Move to Oracle'}</button>
          </>
        )}>
        {move && (
          <form id="moveForm" onSubmit={doMove}>
            <p style={{ fontSize: '0.875rem', color: 'var(--text-muted)', marginTop: 0, marginBottom: '1rem' }}>
              The costs you tick end the day before this date and an Oracle server starts on it. Old months keep their old figures.
            </p>
            <div className="form-group">
              <label className="form-label" htmlFor="m-date">Move on</label>
              <input id="m-date" type="date" className="form-input" required value={move.date} onChange={(e) => setMove({ ...move, date: e.target.value, end: {} })} />
            </div>
            <div style={{ display: 'grid', gap: '0.6rem', gridTemplateColumns: 'repeat(2, minmax(0, 1fr))', marginBottom: '0.75rem' }}>
              <div className="form-group" style={{ marginBottom: 0 }}><label className="form-label" htmlFor="m-ocpu">OCPUs</label>
                <input id="m-ocpu" type="number" min="0.1" step="0.1" className="form-input" value={move.ocpus} onChange={(e) => setMove({ ...move, ocpus: e.target.value })} /></div>
              <div className="form-group" style={{ marginBottom: 0 }}><label className="form-label" htmlFor="m-mem">Memory (GB)</label>
                <input id="m-mem" type="number" min="0.1" step="0.1" className="form-input" value={move.memoryGb} onChange={(e) => setMove({ ...move, memoryGb: e.target.value })} /></div>
              <div className="form-group" style={{ marginBottom: 0 }}><label className="form-label" htmlFor="m-disk">Disk (GB)</label>
                <input id="m-disk" type="number" min="1" step="1" className="form-input" value={move.diskGb} onChange={(e) => setMove({ ...move, diskGb: e.target.value })} /></div>
              <div className="form-group" style={{ marginBottom: 0 }}><label className="form-label" htmlFor="m-vpu">Disk performance (VPU)</label>
                <input id="m-vpu" type="number" min="0" max="120" step="10" className="form-input" value={move.vpu} onChange={(e) => setMove({ ...move, vpu: e.target.value })} /></div>
            </div>
            <label style={{ display: 'flex', gap: '0.5rem', alignItems: 'center', marginBottom: '1rem', fontSize: '0.875rem' }}>
              <input type="checkbox" checked={move.freeAllowance} onChange={(e) => setMove({ ...move, freeAllowance: e.target.checked })} />
              Use Oracle's free allowance
            </label>
            <fieldset style={{ border: '1px solid var(--border, #e2e8f0)', borderRadius: 'var(--radius-xs)', padding: '0.6rem 0.8rem', marginBottom: '0.9rem' }}>
              <legend style={{ fontSize: '0.8125rem', fontWeight: 600, padding: '0 0.3rem' }}>Costs that end</legend>
              {movable.length === 0 ? (
                <p style={{ fontSize: '0.8125rem', color: 'var(--text-muted)', margin: 0 }}>No running cost to end on this date.</p>
              ) : movable.map((c) => (
                <label key={c.id} style={{ display: 'flex', gap: '0.5rem', alignItems: 'center', fontSize: '0.875rem', padding: '0.2rem 0' }}>
                  <input type="checkbox" checked={!!move.end[c.id]} onChange={(e) => setMove({ ...move, end: { ...move.end, [c.id]: e.target.checked } })} />
                  {c.name} ({CATEGORY_LABEL[c.category]})
                </label>
              ))}
            </fieldset>
            {moveNumbers && (
              <div className="card" style={{ padding: '0.7rem 0.9rem', fontSize: '0.875rem' }}>
                <div>Before: about <strong>{rupees(moveNumbers.before)}</strong> a month</div>
                <div>After: about <strong>{rupees(moveNumbers.after)}</strong> a month</div>
                <div style={{ color: 'var(--text-muted)', fontSize: '0.75rem', marginTop: '0.3rem' }}>An estimate for a normal month. Enter the real bill when it comes.</div>
              </div>
            )}
          </form>
        )}
      </Modal>
    </div>
  );
};
