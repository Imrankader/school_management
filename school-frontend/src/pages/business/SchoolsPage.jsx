import React, { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { Link } from 'react-router-dom';
import { RefreshCw, Search, Tag } from 'lucide-react';
import { businessService } from '../../services/businessService';
import { useToast } from '../../context/ToastContext';
import { Modal } from '../../components/common/Modal';
import { MonthPicker, useBusinessMonth } from '../../components/business/MonthPicker';
import { PageError, PageSkeleton } from '../../components/business/BusinessState';
import { SCHOOL_STATUS, errorText } from '../../components/business/labels';
import { bytes, monthLabel, rupees } from '../../utils/money';

const todayInIndia = () => new Date().toLocaleDateString('en-CA', { timeZone: 'Asia/Kolkata' });

const numberOrEmpty = (value) => (value === null || value === undefined ? '' : String(value));

const balanceText = (balance) => {
  if (balance === null || balance === undefined) return { text: '–' };
  const b = Number(balance);
  if (b > 0) return { text: `${rupees(b)} due`, color: 'var(--danger)' };
  if (b < 0) return { text: `${rupees(-b)} ahead` };
  return { text: 'Paid up' };
};

const EMPTY_FORM = { price: '', setupFee: '0', startDate: '', endDate: '', note: '' };

const formFrom = (contract) => (contract
  ? {
    price: numberOrEmpty(contract.agreedAnnualPrice),
    setupFee: numberOrEmpty(contract.setupFee),
    startDate: contract.startDate || '',
    endDate: contract.endDate || '',
    note: contract.note || '',
  }
  : { ...EMPTY_FORM, startDate: todayInIndia() });

// Owner Schools page: one row per school, with its price, its cost share and whether it pays for itself.
export const SchoolsPage = () => {
  const [month, setMonth] = useBusinessMonth();
  const { addToast } = useToast();
  const [state, setState] = useState({ status: 'loading', data: null, error: '' });
  const [search, setSearch] = useState('');
  const latest = useRef(0);

  // "Set price" dialog. target: { id, name, contract, suggestion } for a school, or a deleted school's contract.
  const [target, setTarget] = useState(null);
  const [form, setForm] = useState(EMPTY_FORM);
  const [saving, setSaving] = useState(false);
  const [measuring, setMeasuring] = useState(false);

  const load = useCallback(async () => {
    const mine = ++latest.current;
    setState((s) => ({ ...s, status: 'loading', error: '' }));
    try {
      const res = await businessService.getSchools(month);
      if (mine !== latest.current) return;
      if (res.success && res.data) setState({ status: 'ready', data: res.data, error: '' });
      else setState({ status: 'error', data: null, error: res.message || 'The server sent no figures.' });
    } catch (err) {
      if (mine !== latest.current) return;
      setState({ status: 'error', data: null, error: errorText(err, 'Check your connection and try again.') });
    }
  }, [month]);

  useEffect(() => { load(); }, [load]);

  const rows = useMemo(() => {
    const all = state.data?.schools || [];
    const q = search.trim().toLowerCase();
    return q ? all.filter((s) => (s.name || '').toLowerCase().includes(q)) : all;
  }, [state.data, search]);

  const openSetPrice = (school) => {
    setTarget({
      id: school.id,
      name: school.name,
      contract: school.contract,
      students: school.students,
      yearlyCost: school.yearlyCost,
      suggestedPrice: school.suggestedPrice,
    });
    setForm(formFrom(school.contract));
  };

  const openEndContract = (deleted) => {
    const c = deleted.contract;
    setTarget({ id: c.schoolId, name: c.schoolName, contract: c, endOnly: true });
    setForm({ ...formFrom(c), endDate: c.endDate || todayInIndia() });
  };

  const save = async (e) => {
    e.preventDefault();
    if (!target) return;
    if (form.price === '' || Number(form.price) < 0) {
      addToast('Enter the agreed yearly price.', 'warning');
      return;
    }
    if (!form.startDate) {
      addToast('Enter the date the contract starts.', 'warning');
      return;
    }
    setSaving(true);
    try {
      const res = await businessService.saveContract(target.id, {
        agreedAnnualPrice: Number(form.price),
        setupFee: form.setupFee === '' ? 0 : Number(form.setupFee),
        startDate: form.startDate,
        endDate: form.endDate || null,
        note: form.note.trim() || null,
      });
      if (res.success === false) throw new Error(res.message);
      addToast(target.endOnly ? `The contract of ${target.name} now ends on ${form.endDate}.` : `The price of ${target.name} was saved.`, 'success');
      setTarget(null);
      load();
    } catch (err) {
      addToast(errorText(err, err.message || 'The price could not be saved.'), 'error');
    } finally {
      setSaving(false);
    }
  };

  const measureAgain = async () => {
    setMeasuring(true);
    try {
      const res = await businessService.measureUsage();
      const r = res.data;
      if (r?.complete) addToast('The data sizes were measured again.', 'success');
      else addToast(`Measured, but not every database could be read${r?.failed?.length ? ` (${r.failed.join(', ')})` : ''}.`, 'warning');
      load();
    } catch (err) {
      addToast(errorText(err, 'The sizes could not be measured.'), 'error');
    } finally {
      setMeasuring(false);
    }
  };

  const header = (
    <div className="page-header" style={{ marginBottom: '1.25rem' }}>
      <div>
        <h1 className="page-title">Schools</h1>
        <p className="page-subtitle">{monthLabel(month)}</p>
      </div>
      <MonthPicker month={month} onChange={setMonth} />
    </div>
  );

  if (state.status === 'loading' && !state.data) return <div>{header}<PageSkeleton cards={2} /></div>;
  if (state.status === 'error') return <div>{header}<PageError message={state.error} onRetry={load} /></div>;

  const d = state.data;
  const deletedContracts = d.deletedContracts || [];

  return (
    <div style={{ opacity: state.status === 'loading' ? 0.6 : 1 }}>
      {header}

      <div className="card" style={{ padding: '0.75rem 1rem', marginBottom: '1rem' }}>
        <div className="form-group" style={{ marginBottom: 0, maxWidth: '22rem', position: 'relative' }}>
          <label className="form-label" htmlFor="school-search">Search schools</label>
          <div style={{ position: 'relative' }}>
            <Search size={14} style={{ position: 'absolute', left: '0.65rem', top: '50%', transform: 'translateY(-50%)', color: 'var(--text-muted)' }} />
            <input id="school-search" type="search" className="form-input" style={{ paddingLeft: '2rem' }} placeholder="School name"
              value={search} onChange={(e) => setSearch(e.target.value)} />
          </div>
        </div>
      </div>

      <div className="table-container">
        <div className="table-responsive">
          <table className="table">
            <thead>
              <tr>
                <th>School</th>
                <th style={{ textAlign: 'right' }}>Students</th>
                <th style={{ textAlign: 'right' }}>Active users</th>
                <th style={{ textAlign: 'right' }}>Requests</th>
                <th style={{ textAlign: 'right' }}>Data</th>
                <th style={{ textAlign: 'right' }}>Agreed price</th>
                <th style={{ textAlign: 'right' }}>Suggested price</th>
                <th style={{ textAlign: 'right' }}>Cost share</th>
                <th style={{ textAlign: 'right' }}>Profit</th>
                <th style={{ textAlign: 'right' }}>Balance</th>
                <th>Status</th>
                <th aria-label="Actions" />
              </tr>
            </thead>
            <tbody>
              {rows.length === 0 ? (
                <tr>
                  <td colSpan="12" style={{ textAlign: 'center', color: 'var(--text-muted)', padding: '2.5rem' }}>
                    {(d.schools || []).length === 0 ? 'There are no schools yet. Add a school as Super Admin first.' : 'No school matches that name.'}
                  </td>
                </tr>
              ) : rows.map((s) => {
                const status = SCHOOL_STATUS[s.status] || { text: s.status, badge: 'badge-secondary' };
                const bal = balanceText(s.balance);
                return (
                  <tr key={s.id}>
                    <td style={{ fontWeight: 600 }}>
                      {s.name}
                      {!s.active && <span className="badge badge-secondary" style={{ marginLeft: '0.4rem' }}>Inactive</span>}
                    </td>
                    <td style={{ textAlign: 'right' }}>{s.students}</td>
                    <td style={{ textAlign: 'right' }}>{s.activeUsers}</td>
                    <td style={{ textAlign: 'right' }}>{Number(s.requests).toLocaleString('en-IN')}</td>
                    <td style={{ textAlign: 'right' }}>{bytes(s.dataBytes)}</td>
                    <td style={{ textAlign: 'right' }}>{s.contract ? rupees(s.contract.agreedAnnualPrice) : '–'}</td>
                    <td style={{ textAlign: 'right' }}>
                      {s.suggestedPrice === null ? '–' : (
                        <>
                          {rupees(s.suggestedPrice)}
                          <div style={{ fontSize: '0.75rem', color: 'var(--text-muted)', whiteSpace: 'nowrap' }}>costs {rupees(s.yearlyCost)}</div>
                        </>
                      )}
                    </td>
                    <td style={{ textAlign: 'right' }}>{rupees(s.costShare)}</td>
                    <td style={{ textAlign: 'right', color: s.status !== 'NO_PRICE' && Number(s.profit) < 0 ? 'var(--danger)' : undefined }}>
                      {s.status === 'NO_PRICE' ? '–' : rupees(s.profit)}
                    </td>
                    <td style={{ textAlign: 'right', color: bal.color }}>{bal.text}</td>
                    <td><span className={`badge ${status.badge}`}>{status.text}</span></td>
                    <td style={{ textAlign: 'right' }}>
                      <button type="button" className="btn btn-secondary btn-sm" onClick={() => openSetPrice(s)}>
                        <Tag size={13} /> {s.contract ? 'Change price' : 'Set price'}
                      </button>
                    </td>
                  </tr>
                );
              })}
            </tbody>
          </table>
        </div>
      </div>

      <div style={{ color: 'var(--text-muted)', fontSize: '0.8125rem', margin: '0.9rem 0 1.25rem', lineHeight: 1.6 }}>
        <p style={{ margin: '0 0 0.4rem' }}>
          Cost share is an estimate. All schools use the same server, so it is divided by how much each school uses.
        </p>
        <p style={{ margin: '0 0 0.4rem' }}>
          Suggested price, a year: what your regular costs come to for that number of students, set so that {Number(d.targetMarginPercent)}% of the price is your profit, rounded up to ₹500.
          It goes down for everyone when more schools share the costs. One-time costs are left out.{' '}
          <Link to="/business/costs#settings">Change the profit in the settings</Link>
        </p>
        <p style={{ margin: '0 0 0.4rem' }}>
          {d.countingSince ? `Counting since ${d.countingSince}.` : 'Counting starts when the first school uses the app.'}
          {' '}Whole database: {bytes(d.totalDatabaseBytes)}.
          {d.deletedSchools?.count > 0 && ` Deleted schools still hold ${bytes(d.deletedSchools.bytes)} (${d.deletedSchools.count}).`}
        </p>
        {!d.storageComplete && (
          <p style={{ margin: '0 0 0.4rem', color: 'var(--warning)' }}>
            One database could not be measured, so the data sizes are incomplete.
          </p>
        )}
        <button type="button" className="btn btn-secondary btn-sm" onClick={measureAgain} disabled={measuring}>
          <RefreshCw size={13} /> {measuring ? 'Measuring...' : 'Measure again'}
        </button>
      </div>

      {deletedContracts.length > 0 && (
        <section style={{ marginBottom: '1.25rem' }}>
          <h2 style={{ fontSize: '1rem', fontWeight: 700, marginBottom: '0.3rem' }}>Deleted schools with a contract</h2>
          <p style={{ color: 'var(--text-muted)', fontSize: '0.8125rem', margin: '0 0 0.6rem' }}>
            A contract keeps earning until it has an end date. End it here once the school has left.
          </p>
          <div className="table-container">
            <div className="table-responsive">
              <table className="table">
                <thead>
                  <tr><th>School</th><th style={{ textAlign: 'right' }}>Agreed price</th><th>Ends</th><th style={{ textAlign: 'right' }}>Balance</th><th aria-label="Actions" /></tr>
                </thead>
                <tbody>
                  {deletedContracts.map((x) => (
                    <tr key={x.contract.schoolId}>
                      <td style={{ fontWeight: 600 }}>{x.contract.schoolName}</td>
                      <td style={{ textAlign: 'right' }}>{rupees(x.contract.agreedAnnualPrice)}</td>
                      <td>{x.contract.endDate || 'No end date'}</td>
                      <td style={{ textAlign: 'right' }}>{balanceText(x.balance).text}</td>
                      <td style={{ textAlign: 'right' }}>
                        <button type="button" className="btn btn-secondary btn-sm" onClick={() => openEndContract(x)}>End contract</button>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          </div>
        </section>
      )}

      <Modal
        isOpen={!!target}
        onClose={() => setTarget(null)}
        title={target ? `${target.endOnly ? 'End contract' : target.contract ? 'Change price' : 'Set price'}: ${target.name}` : ''}
        icon={Tag}
        footer={(
          <>
            <button type="button" className="btn btn-secondary" onClick={() => setTarget(null)}>Cancel</button>
            <button type="submit" form="contractForm" className="btn btn-primary" disabled={saving}>{saving ? 'Saving...' : 'Save'}</button>
          </>
        )}
      >
        {target && (
          <form id="contractForm" onSubmit={save}>
            {!target.endOnly && (
              <div className="card" style={{ padding: '0.7rem 0.9rem', marginBottom: '1rem', background: 'var(--primary-light)', border: '1px solid var(--primary-border)' }}>
                {target.suggestedPrice === null ? (
                  <div style={{ fontSize: '0.875rem', color: 'var(--text-main)' }}>
                    {target.students > 0 ? 'Enter your hosting costs first, then a price can be worked out.' : 'This school has no students yet, so no price can be worked out.'}
                  </div>
                ) : (
                  <>
                    <div style={{ fontSize: '0.875rem', color: 'var(--text-main)' }}>
                      Suggested price: <strong>{rupees(target.suggestedPrice)}</strong> a year
                      <div style={{ color: 'var(--text-muted)' }}>{target.students} students cost you about {rupees(target.yearlyCost)} a year.</div>
                    </div>
                    <button type="button" className="btn btn-secondary btn-sm" style={{ marginTop: '0.5rem' }}
                      onClick={() => setForm({ ...form, price: String(target.suggestedPrice) })}>
                      Use this
                    </button>
                  </>
                )}
              </div>
            )}
            <div className="form-group">
              <label className="form-label" htmlFor="c-price">Agreed price per year (₹)</label>
              <input id="c-price" type="number" min="0" step="0.01" className="form-input" required value={form.price}
                readOnly={target.endOnly} onChange={(e) => setForm({ ...form, price: e.target.value })} />
            </div>
            <div className="form-group">
              <label className="form-label" htmlFor="c-setup">Setup fee (₹)</label>
              <input id="c-setup" type="number" min="0" step="0.01" className="form-input" value={form.setupFee}
                readOnly={target.endOnly} onChange={(e) => setForm({ ...form, setupFee: e.target.value })} />
            </div>
            <div className="form-group">
              <label className="form-label" htmlFor="c-start">Starts on</label>
              <input id="c-start" type="date" className="form-input" required value={form.startDate}
                readOnly={target.endOnly} onChange={(e) => setForm({ ...form, startDate: e.target.value })} />
            </div>
            <div className="form-group">
              <label className="form-label" htmlFor="c-end">Ends on (leave empty if it has no end)</label>
              <input id="c-end" type="date" className="form-input" value={form.endDate} min={form.startDate || undefined}
                onChange={(e) => setForm({ ...form, endDate: e.target.value })} />
            </div>
            {!target.endOnly && (
              <div className="form-group">
                <label className="form-label" htmlFor="c-note">Note (optional)</label>
                <input id="c-note" type="text" className="form-input" maxLength={500} value={form.note}
                  onChange={(e) => setForm({ ...form, note: e.target.value })} />
              </div>
            )}
          </form>
        )}
      </Modal>
    </div>
  );
};
