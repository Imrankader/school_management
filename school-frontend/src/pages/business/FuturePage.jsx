import React, { useCallback, useEffect, useRef, useState } from 'react';
import { Link } from 'react-router-dom';
import { Bar, BarChart, CartesianGrid, Legend, ResponsiveContainer, Tooltip, XAxis, YAxis } from 'recharts';
import { businessService } from '../../services/businessService';
import { useToast } from '../../context/ToastContext';
import { PageError, PageSkeleton } from '../../components/business/BusinessState';
import { errorText } from '../../components/business/labels';
import { rupees, rupeesShort } from '../../utils/money';

const FIXED = [10, 25, 50];

// Owner Future page: what the business would earn and spend a year with more schools. An estimate only.
export const FuturePage = () => {
  const { addToast } = useToast();
  const [own, setOwn] = useState('100');
  const [asked, setAsked] = useState(100);
  const [state, setState] = useState({ status: 'loading', data: null, settings: null, error: '' });
  const latest = useRef(0);

  const load = useCallback(async (extra) => {
    const mine = ++latest.current;
    setState((s) => ({ ...s, status: 'loading', error: '' }));
    try {
      const list = FIXED.includes(extra) ? FIXED : [...FIXED, extra];
      const [projection, settings] = await Promise.all([businessService.getProjection(list.join(',')), businessService.getSettings()]);
      if (mine !== latest.current) return;
      if (projection.success && projection.data) setState({ status: 'ready', data: projection.data, settings: settings.data || null, error: '' });
      else setState({ status: 'error', data: null, settings: null, error: projection.message || 'The server sent no figures.' });
    } catch (err) {
      if (mine !== latest.current) return;
      setState({ status: 'error', data: null, settings: null, error: errorText(err, 'Check your connection and try again.') });
    }
  }, []);

  useEffect(() => { load(asked); }, [load, asked]);

  const applyOwn = (e) => {
    e.preventDefault();
    const n = Number(own);
    if (!Number.isInteger(n) || n < 1 || n > 10000) {
      addToast('Enter a number of schools from 1 to 10,000.', 'warning');
      return;
    }
    setAsked(n);
  };

  const header = (
    <div className="page-header" style={{ marginBottom: '1.25rem' }}>
      <div>
        <h1 className="page-title">Future</h1>
        <p className="page-subtitle">Estimate, not a promise</p>
      </div>
    </div>
  );

  if (state.status === 'loading' && !state.data) return <div>{header}<PageSkeleton cards={2} /></div>;
  if (state.status === 'error') return <div>{header}<PageError message={state.error} onRetry={() => load(asked)} /></div>;

  const d = state.data;
  const rows = [...d.rows].sort((a, b) => a.schools - b.schools);
  const whole = (v) => Math.round(Number(v));
  const chart = rows.map((r) => ({ label: `${r.schools} schools`, income: whole(r.income), cost: whole(r.cost), profit: whole(r.profit) }));

  return (
    <div style={{ opacity: state.status === 'loading' ? 0.6 : 1 }}>
      {header}

      <div style={{ display: 'grid', gap: '1.25rem' }}>
        <section className="card" style={{ padding: '1rem 1.1rem', minWidth: 0 }}>
          <h2 style={{ fontSize: '1rem', fontWeight: 700, marginBottom: '0.15rem' }}>What a year could look like</h2>
          <p style={{ color: 'var(--text-muted)', fontSize: '0.8125rem', margin: '0 0 0.75rem' }}>Per year, if you had this many schools paying the average price.</p>
          <div className="table-responsive">
            <table className="table">
              <thead><tr><th>Schools</th><th style={{ textAlign: 'right' }}>Income</th><th style={{ textAlign: 'right' }}>Cost</th><th style={{ textAlign: 'right' }}>Profit</th></tr></thead>
              <tbody>
                {rows.map((r) => (
                  <tr key={r.schools}>
                    <td style={{ fontWeight: 600 }}>{r.schools}{!FIXED.includes(r.schools) && <span className="badge badge-secondary" style={{ marginLeft: '0.4rem' }}>Your number</span>}</td>
                    <td style={{ textAlign: 'right' }}>{rupees(whole(r.income))}</td>
                    <td style={{ textAlign: 'right' }}>{rupees(whole(r.cost))}</td>
                    <td style={{ textAlign: 'right', color: Number(r.profit) < 0 ? 'var(--danger)' : undefined, fontWeight: 600 }}>{rupees(whole(r.profit))}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>

          <form onSubmit={applyOwn} style={{ display: 'flex', gap: '0.5rem', alignItems: 'end', flexWrap: 'wrap', margin: '0.9rem 0' }}>
            <div className="form-group" style={{ marginBottom: 0 }}>
              <label className="form-label" htmlFor="own-number">Try your own number of schools</label>
              <input id="own-number" type="number" min="1" max="10000" step="1" className="form-input" style={{ width: '10rem' }} value={own} onChange={(e) => setOwn(e.target.value)} />
            </div>
            <button type="submit" className="btn btn-secondary">Show</button>
          </form>

          <div style={{ width: '100%', height: 260 }}>
            <ResponsiveContainer>
              <BarChart data={chart} margin={{ top: 8, right: 8, left: 0, bottom: 0 }}>
                <CartesianGrid strokeDasharray="3 3" vertical={false} />
                <XAxis dataKey="label" tick={{ fontSize: 11 }} />
                <YAxis tickFormatter={rupeesShort} tick={{ fontSize: 11 }} width={60} />
                <Tooltip formatter={(value) => rupees(value)} />
                <Legend />
                <Bar dataKey="income" name="Income" fill="var(--primary)" radius={[3, 3, 0, 0]} />
                <Bar dataKey="cost" name="Cost" fill="var(--warning)" radius={[3, 3, 0, 0]} />
                <Bar dataKey="profit" name="Profit" fill="var(--success)" radius={[3, 3, 0, 0]} />
              </BarChart>
            </ResponsiveContainer>
          </div>
        </section>

        <section className="card" style={{ padding: '1rem 1.1rem', minWidth: 0 }}>
          <h2 style={{ fontSize: '1rem', fontWeight: 700, marginBottom: '0.6rem' }}>What this assumes</h2>
          <ul style={{ margin: 0, paddingLeft: '1.1rem', fontSize: '0.875rem', lineHeight: 1.7, color: 'var(--text-main)' }}>
            {d.averagePrice === null ? (
              <li>There is no price yet, so the income is ₹0. Enter your hosting costs or agree a price with a school first.</li>
            ) : (
              <li>Every school pays the average yearly price: <strong>{rupees(d.averagePrice)}</strong>. {d.agreed ? 'It is the average of your current agreed prices.' : 'No price is agreed yet, so it is the average of the suggested prices. Those go down when more schools share the costs.'}</li>
            )}
            <li>One server carries <strong>{d.schoolsPerServer}</strong> schools. This is your assumption, not measured.</li>
            <li>Support costs <strong>{rupees(state.settings?.supportCostPerSchoolMonth)}</strong> a school a month.</li>
            <li>Server and database costs grow with the number of servers. Other costs stay as they are this month.</li>
            <li>One-time costs are left out.</li>
          </ul>
          <p style={{ margin: '0.8rem 0 0', fontSize: '0.875rem' }}>
            <Link to="/business/costs#settings">Change these in the settings</Link>
          </p>
        </section>
      </div>
    </div>
  );
};
