import React, { useCallback, useEffect, useRef, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { Bar, CartesianGrid, ComposedChart, Legend, Line, ResponsiveContainer, Tooltip, XAxis, YAxis } from 'recharts';
import { Coins, Receipt, Scale, School as SchoolIcon } from 'lucide-react';
import { businessService } from '../../services/businessService';
import { MonthPicker, useBusinessMonth } from '../../components/business/MonthPicker';
import { PageError, PageSkeleton } from '../../components/business/BusinessState';
import { CATEGORY_LABEL, errorText } from '../../components/business/labels';
import { monthLabel, rupees, rupeesShort } from '../../utils/money';

const SEVERITY_COLOUR = { danger: 'var(--danger)', warning: 'var(--warning)', info: 'var(--primary)' };
const PAGE_LABEL = { costs: 'Costs', schools: 'Schools', payments: 'Payments' };

const shortMonth = (month) => {
  const year = month.split('-')[0];
  return `${monthLabel(month).slice(0, 3)} ${year.slice(2)}`;
};

// Owner Overview: the four numbers that matter, twelve months of earned / cost / profit, what to do next,
// where the money goes, and the financial year so far (April to March).
export const OverviewPage = () => {
  const [month, setMonth] = useBusinessMonth();
  const navigate = useNavigate();
  const [state, setState] = useState({ status: 'loading', data: null, error: '' });
  const [showNumbers, setShowNumbers] = useState(false);
  const latest = useRef(0);

  const load = useCallback(async () => {
    const mine = ++latest.current;
    setState((s) => ({ ...s, status: 'loading', error: '' }));
    try {
      const res = await businessService.getOverview(month);
      if (mine !== latest.current) return;
      if (res.success && res.data) setState({ status: 'ready', data: res.data, error: '' });
      else setState({ status: 'error', data: null, error: res.message || 'The server sent no figures.' });
    } catch (err) {
      if (mine !== latest.current) return;
      setState({ status: 'error', data: null, error: errorText(err, 'Check your connection and try again.') });
    }
  }, [month]);

  useEffect(() => { load(); }, [load]);

  const header = (
    <div className="page-header" style={{ marginBottom: '1.25rem' }}>
      <div>
        <h1 className="page-title">Overview</h1>
        <p className="page-subtitle">{monthLabel(month)}</p>
      </div>
      <MonthPicker month={month} onChange={setMonth} />
    </div>
  );

  if (state.status === 'loading' && !state.data) return <div>{header}<PageSkeleton /></div>;
  if (state.status === 'error') return <div>{header}<PageError message={state.error} onRetry={load} /></div>;

  const d = state.data;
  const losing = Number(d.profit) < 0;
  const credits = Number(d.creditsCovered);
  const totalCost = Number(d.cost);
  const openPage = (page) => navigate(`/business/${page === 'overview' ? '' : page}?month=${month}`);

  return (
    <div style={{ opacity: state.status === 'loading' ? 0.6 : 1 }}>
      {header}

      <div className="stat-grid">
        <div className="stat-card">
          <div>
            <div className="stat-label">Earned</div>
            <div className="stat-value">{rupees(d.earned)}</div>
            <div className="stat-subtext">Received {rupees(d.received)}</div>
          </div>
          <div className="stat-icon indigo"><Coins size={20} /></div>
        </div>
        <div className="stat-card">
          <div>
            <div className="stat-label">Cost</div>
            <div className="stat-value">{rupees(d.cost)}</div>
            <div className="stat-subtext">
              {!d.hasCosts ? 'No costs entered yet' : credits > 0 ? `${rupees(credits)} covered by credits` : 'Estimates and real bills'}
            </div>
          </div>
          <div className="stat-icon amber"><Receipt size={20} /></div>
        </div>
        <div className="stat-card">
          <div>
            <div className="stat-label">{losing ? 'Loss' : 'Profit'}</div>
            <div className="stat-value" style={{ color: losing ? 'var(--danger)' : undefined }}>{rupees(d.profit)}</div>
            <div className="stat-subtext">
              {d.marginPercent === null || d.marginPercent === undefined ? 'Nothing earned this month' : `Margin ${d.marginPercent}%`}
            </div>
          </div>
          <div className={`stat-icon ${losing ? 'rose' : 'emerald'}`}><Scale size={20} /></div>
        </div>
        <div className="stat-card">
          <div>
            <div className="stat-label">Schools to break even</div>
            <div className="stat-value">{d.breakEvenSchools === null || d.breakEvenSchools === undefined ? '–' : d.breakEvenSchools}</div>
            <div className="stat-subtext">You have {d.payingSchools} paying {d.payingSchools === 1 ? 'school' : 'schools'}</div>
          </div>
          <div className="stat-icon indigo"><SchoolIcon size={20} /></div>
        </div>
      </div>

      <section className="card" style={{ padding: '1rem 1.1rem', marginBottom: '1.25rem' }}>
        <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', gap: '0.5rem', flexWrap: 'wrap', marginBottom: '0.75rem' }}>
          <h2 style={{ fontSize: '1rem', fontWeight: 700, margin: 0 }}>Earned, cost and profit, last 12 months</h2>
          <button type="button" className="btn btn-secondary btn-sm" onClick={() => setShowNumbers(!showNumbers)} aria-expanded={showNumbers}>
            {showNumbers ? 'Hide numbers' : 'Show numbers'}
          </button>
        </div>
        <div style={{ width: '100%', height: 280 }}>
          <ResponsiveContainer>
            <ComposedChart data={d.trend.map((t) => ({ ...t, label: shortMonth(t.month), earned: Number(t.earned), cost: Number(t.cost), profit: Number(t.profit) }))}
              margin={{ top: 8, right: 8, left: 0, bottom: 0 }}>
              <CartesianGrid strokeDasharray="3 3" vertical={false} />
              <XAxis dataKey="label" tick={{ fontSize: 11 }} interval="preserveStartEnd" />
              <YAxis tickFormatter={rupeesShort} tick={{ fontSize: 11 }} width={56} />
              <Tooltip formatter={(value) => rupees(value)} />
              <Legend />
              <Bar dataKey="earned" name="Earned" fill="var(--primary)" radius={[3, 3, 0, 0]} />
              <Bar dataKey="cost" name="Cost" fill="var(--warning)" radius={[3, 3, 0, 0]} />
              <Line dataKey="profit" name="Profit" type="monotone" stroke="var(--success)" strokeWidth={2} dot={{ r: 3 }} />
            </ComposedChart>
          </ResponsiveContainer>
        </div>
        {showNumbers && (
          <div className="table-responsive" style={{ marginTop: '0.75rem' }}>
            <table className="table">
              <thead><tr><th>Month</th><th style={{ textAlign: 'right' }}>Earned</th><th style={{ textAlign: 'right' }}>Cost</th><th style={{ textAlign: 'right' }}>Profit</th></tr></thead>
              <tbody>
                {d.trend.map((t) => (
                  <tr key={t.month}>
                    <td>{monthLabel(t.month)}</td>
                    <td style={{ textAlign: 'right' }}>{rupees(t.earned)}</td>
                    <td style={{ textAlign: 'right' }}>{rupees(t.cost)}</td>
                    <td style={{ textAlign: 'right', color: Number(t.profit) < 0 ? 'var(--danger)' : undefined }}>{rupees(t.profit)}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </section>

      <section style={{ marginBottom: '1.25rem' }}>
        <h2 style={{ fontSize: '1rem', fontWeight: 700, marginBottom: '0.6rem' }}>What to do next</h2>
        {d.advice.length === 0 ? (
          <div className="card" style={{ padding: '0.9rem 1.1rem', color: 'var(--text-muted)', fontSize: '0.875rem' }}>
            Nothing needs your attention right now.
          </div>
        ) : (
          <div style={{ display: 'grid', gap: '0.6rem' }}>
            {d.advice.map((a, i) => (
              <div key={`${a.code}-${i}`} className="card"
                style={{ padding: '0.75rem 1rem', display: 'flex', alignItems: 'center', justifyContent: 'space-between', gap: '0.75rem', flexWrap: 'wrap',
                  borderLeft: `4px solid ${SEVERITY_COLOUR[a.severity] || 'var(--primary)'}` }}>
                <span style={{ fontSize: '0.875rem', color: 'var(--text-main)', flex: '1 1 16rem' }}>{a.text}</span>
                {PAGE_LABEL[a.page] && (
                  <button type="button" className="btn btn-secondary btn-sm" onClick={() => openPage(a.page)}>Open {PAGE_LABEL[a.page]}</button>
                )}
              </div>
            ))}
          </div>
        )}
      </section>

      <div className="dash-grid" style={{ display: 'grid', gap: '1.25rem', gridTemplateColumns: 'repeat(auto-fit, minmax(18rem, 1fr))' }}>
        <section className="card" style={{ padding: '1rem 1.1rem' }}>
          <h2 style={{ fontSize: '1rem', fontWeight: 700, marginBottom: '0.6rem' }}>Where the money goes</h2>
          {d.costByCategory.length === 0 ? (
            <p style={{ color: 'var(--text-muted)', fontSize: '0.875rem', margin: 0 }}>No costs in {monthLabel(month)}. Enter them on the Costs page.</p>
          ) : (
            <div className="table-responsive">
              <table className="table">
                <thead><tr><th>Category</th><th style={{ textAlign: 'right' }}>Amount</th><th style={{ textAlign: 'right' }}>Share</th></tr></thead>
                <tbody>
                  {d.costByCategory.map((c) => (
                    <tr key={c.category}>
                      <td>{CATEGORY_LABEL[c.category] || c.category}</td>
                      <td style={{ textAlign: 'right' }}>{rupees(c.amount)}</td>
                      <td style={{ textAlign: 'right' }}>{totalCost > 0 ? `${Math.round((Number(c.amount) * 100) / totalCost)}%` : '–'}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </section>

        <section className="card" style={{ padding: '1rem 1.1rem' }}>
          <h2 style={{ fontSize: '1rem', fontWeight: 700, marginBottom: '0.15rem' }}>This financial year</h2>
          <p style={{ color: 'var(--text-muted)', fontSize: '0.8125rem', margin: '0 0 0.6rem' }}>
            {d.year.label}, April to {monthLabel(month)}
          </p>
          <div className="table-responsive">
            <table className="table">
              <tbody>
                <tr><td>Earned</td><td style={{ textAlign: 'right' }}>{rupees(d.year.earned)}</td></tr>
                <tr><td>Received</td><td style={{ textAlign: 'right' }}>{rupees(d.year.received)}</td></tr>
                <tr><td>Cost</td><td style={{ textAlign: 'right' }}>{rupees(d.year.cost)}</td></tr>
                <tr>
                  <td style={{ fontWeight: 700 }}>{Number(d.year.profit) < 0 ? 'Loss' : 'Profit'}</td>
                  <td style={{ textAlign: 'right', fontWeight: 700, color: Number(d.year.profit) < 0 ? 'var(--danger)' : undefined }}>{rupees(d.year.profit)}</td>
                </tr>
              </tbody>
            </table>
          </div>
        </section>
      </div>
    </div>
  );
};
