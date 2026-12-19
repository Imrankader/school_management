import React from 'react';
import { useSearchParams } from 'react-router-dom';
import { ChevronLeft, ChevronRight } from 'lucide-react';
import { addMonths, currentMonth, monthLabel } from '../../utils/money';

/** The chosen month lives in the address as ?month=2026-12, so a page can be reloaded or shared as it is. */
export const useBusinessMonth = () => {
  const [params, setParams] = useSearchParams();
  const raw = params.get('month');
  const month = /^\d{4}-(0[1-9]|1[0-2])$/.test(raw || '') ? raw : currentMonth();
  const setMonth = (next) => {
    const copy = new URLSearchParams(params);
    copy.set('month', next);
    setParams(copy, { replace: true });
  };
  return [month, setMonth];
};

export const MonthPicker = ({ month, onChange }) => (
  <div style={{ display: 'inline-flex', alignItems: 'center', gap: '0.35rem' }}>
    <button type="button" className="btn btn-secondary btn-sm" aria-label="Previous month"
      onClick={() => onChange(addMonths(month, -1))}>
      <ChevronLeft size={14} />
    </button>
    <input type="month" className="form-input" value={month} aria-label="Month"
      onChange={(e) => e.target.value && onChange(e.target.value)} style={{ width: '10.5rem' }} />
    <button type="button" className="btn btn-secondary btn-sm" aria-label="Next month"
      onClick={() => onChange(addMonths(month, 1))}>
      <ChevronRight size={14} />
    </button>
    <span className="sr-only" style={{ position: 'absolute', left: '-9999px' }}>{monthLabel(month)}</span>
  </div>
);
