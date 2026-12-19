import React, { Suspense, useEffect, useState } from 'react';
import { NavLink, Outlet, useLocation } from 'react-router-dom';
import { useAuth } from '../../context/AuthContext';
import { businessService } from '../../services/businessService';
import { LayoutDashboard, School, Wallet, ReceiptText, TrendingUp, LogOut, Menu } from 'lucide-react';

const NAV_ITEMS = [
  { label: 'Overview', path: '/business', icon: LayoutDashboard, end: true },
  { label: 'Schools', path: '/business/schools', icon: School },
  { label: 'Payments', path: '/business/payments', icon: Wallet },
  { label: 'Costs', path: '/business/costs', icon: ReceiptText },
  { label: 'Future', path: '/business/future', icon: TrendingUp },
];

// The owner's own shell. Built like ManagementLayout (its own short menu) with the phone menu of AppLayout.
// Not Breadcrumb: its home link goes to /admin. The chosen month travels in the address (?month=), so the
// menu links keep it.
export const BusinessLayout = () => {
  const { logout } = useAuth();
  const location = useLocation();
  const [profile, setProfile] = useState(null);
  const [sidebarOpen, setSidebarOpen] = useState(false);

  useEffect(() => {
    let active = true;
    businessService.getMe()
      .then((res) => { if (active && res.success && res.data) setProfile(res.data); })
      .catch(() => {});
    return () => { active = false; };
  }, []);

  const month = new URLSearchParams(location.search).get('month');
  const withMonth = (path) => (month ? `${path}?month=${month}` : path);

  return (
    <div className="app-shell">
      <div className={`sidebar-overlay ${sidebarOpen ? 'open' : ''}`} onClick={() => setSidebarOpen(false)} aria-hidden="true" />
      <aside className={`sidebar ${sidebarOpen ? 'open' : ''}`}>
        <div className="sidebar-header">
          <div style={{ flex: 1, minWidth: 0 }}>
            <div className="sidebar-brand-text">EduCore Business</div>
            <div className="sidebar-brand-sub">Owner</div>
          </div>
        </div>
        <nav className="sidebar-nav">
          {NAV_ITEMS.map(({ label, path, icon: Icon, end }) => (
            <NavLink key={path} to={withMonth(path)} end={end} onClick={() => setSidebarOpen(false)}
              className={() => `nav-link ${(end ? location.pathname === path : location.pathname.startsWith(path)) ? 'active' : ''}`}>
              <Icon size={18} />
              <span>{label}</span>
            </NavLink>
          ))}
        </nav>
        <div className="sidebar-footer">
          <div style={{ minWidth: 0, overflow: 'hidden' }}>
            <div style={{ fontSize: '0.8125rem', fontWeight: 600, color: '#f8fafc', whiteSpace: 'nowrap', overflow: 'hidden', textOverflow: 'ellipsis' }}>
              {profile?.name || 'Owner'}
            </div>
            <div style={{ fontSize: '0.6875rem', color: '#94a3b8', overflow: 'hidden', textOverflow: 'ellipsis' }}>{profile?.email || ''}</div>
          </div>
          <button onClick={logout} title="Sign out" aria-label="Sign out"
            style={{ background: 'none', border: 'none', color: '#94a3b8', cursor: 'pointer', padding: '0.35rem', display: 'flex', alignItems: 'center', borderRadius: 'var(--radius-xs)' }}>
            <LogOut size={16} />
          </button>
        </div>
      </aside>

      <div className="main-content-wrapper">
        <header className="top-navbar">
          <div className="navbar-brand-section">
            <button onClick={() => setSidebarOpen(!sidebarOpen)} className="mobile-menu-btn" aria-label="Toggle Navigation">
              <Menu size={18} />
            </button>
            <span className="navbar-title" style={{ fontSize: '0.875rem', color: 'var(--text-main)', fontWeight: 650, letterSpacing: '-0.01em' }}>
              EduCore Business
            </span>
          </div>
          <div className="navbar-user-section">
            <span className="badge badge-secondary">Owner</span>
            <button onClick={logout} className="btn btn-secondary btn-sm" title="Sign Out">
              <LogOut size={14} />
              <span className="logout-label">Logout</span>
            </button>
          </div>
        </header>
        <main className="page-container">
          {/* Every page is a lazy chunk; without this boundary the first click on a menu item crashes the app. */}
          <Suspense fallback={<div className="page-loading" style={{ padding: '2rem', color: 'var(--text-muted)', fontSize: '0.875rem' }}>Loading...</div>}>
            <Outlet />
          </Suspense>
        </main>
      </div>
    </div>
  );
};
