// Plain helpers for the owner pages: amounts in rupees with Indian grouping, sizes, and month names.
// Pure functions so they can be tested with `node --test school-frontend/tests/`.

const MONTHS = ['January', 'February', 'March', 'April', 'May', 'June', 'July', 'August', 'September',
  'October', 'November', 'December'];

const toNumber = (value) => {
  if (value === null || value === undefined || value === '') return null;
  const n = typeof value === 'number' ? value : Number(value);
  return Number.isFinite(n) ? n : null;
};

/** 45360 -> "₹45,360"; 1234567.5 -> "₹12,34,567.50"; -500 -> "-₹500"; no number -> "–". */
export const rupees = (value) => {
  const n = toNumber(value);
  if (n === null) return '–';
  const cents = Math.round(Math.abs(n) * 100);
  const whole = cents % 100 === 0;
  const text = (cents / 100).toLocaleString('en-IN', {
    minimumFractionDigits: whole ? 0 : 2,
    maximumFractionDigits: 2,
  });
  return `${n < 0 && cents !== 0 ? '-' : ''}₹${text}`;
};

/** 0 -> "0 KB"; 1536 -> "1.5 KB"; 52428800 -> "50 MB". */
export const bytes = (value) => {
  const n = toNumber(value);
  if (n === null) return '–';
  if (n <= 0) return '0 KB';
  const units = ['KB', 'MB', 'GB', 'TB'];
  let size = n / 1024;
  let unit = 0;
  while (size >= 1024 && unit < units.length - 1) {
    size /= 1024;
    unit += 1;
  }
  const shown = size < 10 ? Math.round(size * 10) / 10 : Math.round(size);
  return `${shown} ${units[unit]}`;
};

/** "2026-12" -> "December 2026". Anything else comes back unchanged. */
export const monthLabel = (month) => {
  const match = /^(\d{4})-(\d{2})$/.exec(month || '');
  if (!match) return month || '';
  const index = Number(match[2]) - 1;
  return index >= 0 && index < 12 ? `${MONTHS[index]} ${match[1]}` : month;
};

/** The month it is now in India, as "yyyy-MM", whatever the time zone of this computer. */
export const currentMonth = () =>
  new Date().toLocaleDateString('en-CA', { timeZone: 'Asia/Kolkata' }).slice(0, 7);

/** "2026-12" plus 1 -> "2027-01". */
export const addMonths = (month, delta) => {
  const match = /^(\d{4})-(\d{2})$/.exec(month || '');
  if (!match) return month;
  const total = Number(match[1]) * 12 + (Number(match[2]) - 1) + delta;
  const year = Math.floor(total / 12);
  return `${year}-${String((total % 12) + 1).padStart(2, '0')}`;
};

/** Short form for chart axes: 1500 -> "₹1.5K", 250000 -> "₹2.5L", 20000000 -> "₹2Cr". */
export const rupeesShort = (value) => {
  const n = toNumber(value);
  if (n === null) return '–';
  const abs = Math.abs(n);
  const trim = (x) => String(Math.round(x * 10) / 10);
  let text;
  if (abs >= 1e7) text = `${trim(abs / 1e7)}Cr`;
  else if (abs >= 1e5) text = `${trim(abs / 1e5)}L`;
  else if (abs >= 1e3) text = `${trim(abs / 1e3)}K`;
  else text = trim(abs);
  return `${n < 0 ? '-' : ''}₹${text}`;
};
