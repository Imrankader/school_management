// Per-school colour theme. A school picks ONE colour; the whole palette (buttons, links, badges,
// the dark sidebar, glows) is derived from it and applied as CSS variables on <html>, overriding
// the defaults declared in index.css. No colour set = the default EduCore indigo look.

const STORAGE_KEY = 'theme.color';

export const THEME_PRESETS = [
  { name: 'Indigo (default)', color: null, swatch: '#4f46e5' },
  { name: 'Royal Blue', color: '#2563eb' },
  { name: 'Teal', color: '#0f766e' },
  { name: 'Emerald', color: '#059669' },
  { name: 'Maroon', color: '#9f1239' },
  { name: 'Orange', color: '#ea580c' },
  { name: 'Amber', color: '#b45309' },
  { name: 'Purple', color: '#7c3aed' },
  { name: 'Pink', color: '#db2777' },
  { name: 'Slate', color: '#475569' },
];

export const DEFAULT_SWATCH = '#4f46e5';

export const isValidHex = (value) => typeof value === 'string' && /^#[0-9a-fA-F]{6}$/.test(value);

const clamp = (n, lo, hi) => Math.min(hi, Math.max(lo, n));

const hexToRgb = (hex) => {
  const n = parseInt(hex.slice(1), 16);
  return [(n >> 16) & 255, (n >> 8) & 255, n & 255];
};

const rgbToHex = (rgb) => `#${rgb.map((v) => v.toString(16).padStart(2, '0')).join('')}`;

const rgbToHsl = ([r, g, b]) => {
  const rn = r / 255;
  const gn = g / 255;
  const bn = b / 255;
  const max = Math.max(rn, gn, bn);
  const min = Math.min(rn, gn, bn);
  const l = (max + min) / 2;
  let h = 0;
  let s = 0;
  if (max !== min) {
    const d = max - min;
    s = l > 0.5 ? d / (2 - max - min) : d / (max + min);
    if (max === rn) h = (gn - bn) / d + (gn < bn ? 6 : 0);
    else if (max === gn) h = (bn - rn) / d + 2;
    else h = (rn - gn) / d + 4;
    h *= 60;
  }
  return [h, s * 100, l * 100];
};

const hslToRgb = (h, s, l) => {
  const sn = clamp(s, 0, 100) / 100;
  const ln = clamp(l, 0, 100) / 100;
  const a = sn * Math.min(ln, 1 - ln);
  const f = (n) => {
    const k = (n + h / 30) % 12;
    return ln - a * Math.max(-1, Math.min(k - 3, Math.min(9 - k, 1)));
  };
  return [Math.round(f(0) * 255), Math.round(f(8) * 255), Math.round(f(4) * 255)];
};

const luminance = (rgb) => {
  const [r, g, b] = rgb.map((v) => {
    const c = v / 255;
    return c <= 0.03928 ? c / 12.92 : ((c + 0.055) / 1.055) ** 2.4;
  });
  return 0.2126 * r + 0.7152 * g + 0.0722 * b;
};

const contrastWithWhite = (rgb) => 1.05 / (luminance(rgb) + 0.05);

// White text sits on --primary (buttons, active tabs), so a pale pick is darkened until it reads.
const readablePrimary = (h, s, l) => {
  let pl = l;
  while (pl > 18 && contrastWithWhite(hslToRgb(h, s, pl)) < 4.5) pl -= 1;
  return pl;
};

/** The colour actually used as --primary for a pick (a very light pick is darkened for contrast). */
export const effectivePrimary = (hex) => {
  if (!isValidHex(hex)) return DEFAULT_SWATCH;
  const [h, s, l] = rgbToHsl(hexToRgb(hex));
  return rgbToHex(hslToRgb(h, s, readablePrimary(h, s, l)));
};

export const buildThemeVars = (hex) => {
  const [h, s, l] = rgbToHsl(hexToRgb(hex));
  const pl = readablePrimary(h, s, l);
  const primary = hslToRgb(h, s, pl);
  const bright = hslToRgb(h, s, clamp(pl + 10, 0, 70));
  const inkSat = clamp(s * 0.75, 0, 60);
  return {
    '--primary': rgbToHex(primary),
    // flat colour for the sidebar, dashboard hero and login panel: exactly the (contrast-safe) pick
    '--brand-solid': rgbToHex(primary),
    '--primary-hover': rgbToHex(hslToRgb(h, s * 0.85, clamp(pl - 8, 5, 100))),
    '--primary-deep': rgbToHex(hslToRgb(h, s * 0.75, clamp(pl - 17, 4, 100))),
    '--primary-bright': rgbToHex(bright),
    '--primary-light': rgbToHex(hslToRgb(h, s, 96)),
    '--primary-border': rgbToHex(hslToRgb(h, s, 88)),
    '--primary-glow': `rgba(${primary.join(', ')}, 0.16)`,
    '--primary-rgb': primary.join(', '),
    '--glow-rgb': bright.join(', '),
    '--ink': rgbToHex(hslToRgb(h, inkSat, 11)),
    '--ink-soft': rgbToHex(hslToRgb(h, inkSat, 19)),
  };
};

const THEME_VAR_NAMES = Object.keys(buildThemeVars(DEFAULT_SWATCH));

const setMetaThemeColor = (color) => {
  const meta = document.querySelector('meta[name="theme-color"]');
  if (!meta) return;
  if (!meta.dataset.defaultColor) meta.dataset.defaultColor = meta.getAttribute('content') || '';
  meta.setAttribute('content', color || meta.dataset.defaultColor);
};

export const clearTheme = () => {
  const root = document.documentElement;
  THEME_VAR_NAMES.forEach((name) => root.style.removeProperty(name));
  setMetaThemeColor(null);
};

/** Applies a school colour to the whole app; null/invalid puts the default theme back. */
export const applyTheme = (hex) => {
  if (!isValidHex(hex)) {
    clearTheme();
    return;
  }
  const vars = buildThemeVars(hex);
  const root = document.documentElement;
  Object.entries(vars).forEach(([name, value]) => root.style.setProperty(name, value));
  setMetaThemeColor(vars['--primary']);
};

// Remembered in the browser so a reload paints in the school's colours straight away instead of
// flashing the default first. The server stays the source of truth (it is re-read after sign-in).
export const getCachedTheme = () => {
  try {
    const stored = localStorage.getItem(STORAGE_KEY);
    return isValidHex(stored) ? stored : null;
  } catch {
    return null;
  }
};

export const setCachedTheme = (hex) => {
  try {
    if (isValidHex(hex)) localStorage.setItem(STORAGE_KEY, hex);
    else localStorage.removeItem(STORAGE_KEY);
  } catch {
    // ignore: per-browser convenience only
  }
};

export const applyCachedTheme = () => applyTheme(getCachedTheme());
