import React, { useState, useEffect, useRef } from 'react';
import { schoolService } from '../../services/schoolService';
import { useToast } from '../../context/ToastContext';
import { Breadcrumb } from '../../components/common/Breadcrumb';
import {
  THEME_PRESETS,
  DEFAULT_SWATCH,
  applyTheme,
  effectivePrimary,
  isValidHex,
  setCachedTheme,
} from '../../utils/theme';
import { Check, Palette, RotateCcw, Save, Users, DollarSign, Award } from 'lucide-react';

const sameColor = (a, b) => (a || null) === (b || null);

export const AppearancePage = () => {
  const { addToast } = useToast();
  const [loading, setLoading] = useState(true);
  const [saving, setSaving] = useState(false);
  const [saved, setSaved] = useState(null); // the colour stored for the school (null = default)
  const [draft, setDraft] = useState(null); // the colour being tried out (applied live, not yet stored)
  const [hexText, setHexText] = useState('');
  const savedRef = useRef(null);

  useEffect(() => {
    let cancelled = false;
    schoolService.getOwnTheme()
      .then((res) => {
        if (cancelled) return;
        const color = isValidHex(res?.data?.themeColor) ? res.data.themeColor : null;
        savedRef.current = color;
        setSaved(color);
        setDraft(color);
        setHexText(color || '');
      })
      .catch(() => addToast('Could not load your school theme', 'error'))
      .finally(() => { if (!cancelled) setLoading(false); });
    return () => { cancelled = true; };
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  // Trying a colour repaints the whole app straight away, so the page itself is the preview.
  useEffect(() => {
    if (!loading) applyTheme(draft);
  }, [draft, loading]);

  // Leaving without saving puts the stored theme back.
  useEffect(() => () => applyTheme(savedRef.current), []);

  const choose = (color) => {
    setDraft(color);
    setHexText(color || '');
  };

  const onHexInput = (value) => {
    setHexText(value);
    const normalized = value.startsWith('#') ? value : `#${value}`;
    if (isValidHex(normalized)) setDraft(normalized.toLowerCase());
  };

  const save = async () => {
    try {
      setSaving(true);
      const res = await schoolService.updateOwnTheme(draft);
      const color = isValidHex(res?.data?.themeColor) ? res.data.themeColor : null;
      savedRef.current = color;
      setSaved(color);
      setDraft(color);
      setCachedTheme(color);
      addToast(color ? 'Theme colour saved for your school' : 'Theme reset to the default', 'success');
    } catch (err) {
      addToast(err.response?.data?.message || 'Failed to save theme', 'error');
    } finally {
      setSaving(false);
    }
  };

  const dirty = !sameColor(draft, saved);
  const pickerValue = isValidHex(draft) ? draft : DEFAULT_SWATCH;
  const darkened = isValidHex(draft) && effectivePrimary(draft) !== draft.toLowerCase();

  return (
    <div>
      <Breadcrumb items={[{ label: 'Settings' }, { label: 'Appearance' }]} />

      <div className="page-header" style={{ marginBottom: '1.25rem' }}>
        <div>
          <h1 className="page-title">Appearance</h1>
          <p className="page-subtitle">
            Pick your school's colour. It is used across the admin, teacher and parent portals for everyone in your school.
          </p>
        </div>
        <div style={{ display: 'flex', gap: '0.5rem', alignItems: 'center' }}>
          <button
            className="btn btn-secondary btn-sm"
            onClick={() => choose(null)}
            disabled={loading || draft === null}
            title="Go back to the default EduCore colours"
          >
            <RotateCcw size={13} /> <span>Use default</span>
          </button>
          <button className="btn btn-primary btn-sm" onClick={save} disabled={loading || saving || !dirty}>
            <Save size={14} /> <span>{saving ? 'Saving...' : 'Save theme'}</span>
          </button>
        </div>
      </div>

      <div className="card" style={{ padding: '1.25rem', marginBottom: '1.25rem' }}>
        <h3 style={{ fontSize: '1rem', fontWeight: 600, margin: '0 0 0.25rem', display: 'flex', alignItems: 'center', gap: '0.5rem' }}>
          <Palette size={18} className="text-primary" /> Theme colour
        </h3>
        <p style={{ fontSize: '0.8125rem', color: 'var(--text-muted)', margin: '0 0 1rem' }}>
          Choose a ready-made colour, or pick any colour of your own.
        </p>

        <div style={{ display: 'flex', flexWrap: 'wrap', gap: '0.75rem', marginBottom: '1.25rem' }}>
          {THEME_PRESETS.map((preset) => {
            const swatch = preset.swatch || preset.color;
            const selected = sameColor(draft, preset.color);
            return (
              <button
                key={preset.name}
                type="button"
                onClick={() => choose(preset.color)}
                disabled={loading}
                title={preset.name}
                aria-pressed={selected}
                style={{
                  display: 'flex',
                  flexDirection: 'column',
                  alignItems: 'center',
                  gap: '0.35rem',
                  width: '84px',
                  padding: '0.6rem 0.25rem',
                  background: selected ? 'var(--primary-light)' : 'transparent',
                  border: selected ? '1.5px solid var(--primary)' : '1.5px solid var(--border-subtle)',
                  borderRadius: 'var(--radius-md)',
                  cursor: 'pointer',
                  transition: 'var(--transition)',
                }}
              >
                <span
                  style={{
                    width: '34px',
                    height: '34px',
                    borderRadius: '50%',
                    background: swatch,
                    display: 'flex',
                    alignItems: 'center',
                    justifyContent: 'center',
                    color: '#fff',
                    boxShadow: 'inset 0 0 0 2px rgba(255,255,255,0.35)',
                  }}
                >
                  {selected && <Check size={18} strokeWidth={3} />}
                </span>
                <span style={{ fontSize: '0.6875rem', fontWeight: 600, color: 'var(--text-secondary)', textAlign: 'center', lineHeight: 1.2 }}>
                  {preset.name}
                </span>
              </button>
            );
          })}
        </div>

        <div style={{ display: 'flex', alignItems: 'center', gap: '0.75rem', flexWrap: 'wrap' }}>
          <label style={{ fontSize: '0.8125rem', fontWeight: 600, color: 'var(--text-secondary)' }} htmlFor="customThemeColor">
            Custom colour
          </label>
          <input
            id="customThemeColor"
            type="color"
            value={pickerValue}
            onChange={(e) => choose(e.target.value.toLowerCase())}
            disabled={loading}
            style={{ width: '44px', height: '34px', padding: 0, border: '1px solid var(--border-medium)', borderRadius: 'var(--radius-xs)', background: 'none', cursor: 'pointer' }}
          />
          <input
            type="text"
            className="form-control"
            placeholder="#4f46e5"
            value={hexText}
            maxLength={7}
            onChange={(e) => onHexInput(e.target.value.trim())}
            disabled={loading}
            style={{ width: '110px', fontFamily: 'monospace' }}
            aria-label="Theme colour hex code"
          />
        </div>
        {darkened && (
          <p style={{ fontSize: '0.75rem', color: 'var(--text-muted)', margin: '0.75rem 0 0' }}>
            This colour is very light, so it is shown slightly darker to keep white button text easy to read.
          </p>
        )}
      </div>

      <div className="card" style={{ padding: '1.25rem' }}>
        <h3 style={{ fontSize: '1rem', fontWeight: 600, margin: '0 0 0.25rem' }}>Preview</h3>
        <p style={{ fontSize: '0.8125rem', color: 'var(--text-muted)', margin: '0 0 1rem' }}>
          This is how buttons, badges and the sidebar will look. The whole page is already using your choice.
        </p>
        <div
          style={{
            display: 'grid',
            gridTemplateColumns: 'minmax(150px, 190px) 1fr',
            borderRadius: 'var(--radius-md)',
            overflow: 'hidden',
            border: '1px solid var(--border-subtle)',
          }}
        >
          <div
            style={{
              background: 'var(--bg-sidebar)',
              backgroundImage: 'radial-gradient(130% 55% at 0% 0%, rgba(var(--glow-rgb), 0.2), transparent 62%)',
              padding: '1rem 0.75rem',
              display: 'flex',
              flexDirection: 'column',
              gap: '0.3rem',
              color: '#a3aecb',
              fontSize: '0.8125rem',
            }}
          >
            <div style={{ color: '#fff', fontWeight: 700, marginBottom: '0.5rem' }}>EduCore</div>
            <div style={{ background: 'rgba(255,255,255,0.1)', color: '#fff', fontWeight: 600, borderRadius: 'var(--radius-sm)', padding: '0.45rem 0.6rem', display: 'flex', alignItems: 'center', gap: '0.5rem' }}>
              <Users size={14} /> Students
            </div>
            <div style={{ padding: '0.45rem 0.6rem', display: 'flex', alignItems: 'center', gap: '0.5rem' }}>
              <Award size={14} /> Marks
            </div>
            <div style={{ padding: '0.45rem 0.6rem', display: 'flex', alignItems: 'center', gap: '0.5rem' }}>
              <DollarSign size={14} /> Billing
            </div>
          </div>
          <div style={{ padding: '1rem 1.25rem', display: 'flex', flexDirection: 'column', gap: '0.9rem', background: 'var(--bg-surface)' }}>
            <div style={{ display: 'flex', gap: '0.5rem', flexWrap: 'wrap', alignItems: 'center' }}>
              <button type="button" className="btn btn-primary btn-sm">Primary button</button>
              <button type="button" className="btn btn-secondary btn-sm">Secondary</button>
              <span className="badge badge-primary">Class 10 (A)</span>
              <a href="#preview" onClick={(e) => e.preventDefault()} style={{ color: 'var(--primary)', fontWeight: 600, fontSize: '0.875rem' }}>
                A link
              </a>
            </div>
            <div style={{ background: 'var(--primary-light)', color: 'var(--primary-hover)', border: '1px solid var(--primary-border)', borderRadius: 'var(--radius-sm)', padding: '0.6rem 0.8rem', fontSize: '0.8125rem', fontWeight: 600 }}>
              A highlighted notice looks like this.
            </div>
          </div>
        </div>
      </div>
    </div>
  );
};
