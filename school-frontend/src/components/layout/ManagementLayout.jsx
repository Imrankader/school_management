import React, { Suspense, useEffect, useState } from 'react';
import { Navigate, NavLink, Outlet, useLocation } from 'react-router-dom';
import { useAuth } from '../../context/AuthContext';
import { managementPortalService } from '../../services/managementPortalService';
import {
  LayoutDashboard,
  Users,
  UserCog,
  FileText,
  CalendarClock,
  DollarSign,
  Award,
  GraduationCap,
  Bell,
  Download,
  LogOut,
} from 'lucide-react';

const REPORT_KEYS = [
  'REPORT_STUDENTS',
  'REPORT_STAFF',
  'REPORT_ATTENDANCE',
  'REPORT_FINANCE',
  'REPORT_EXAMINATIONS',
  'REPORT_BOARD_RESULTS',
];

// One entry per MGMT_* module permission key, plus the Report Centre (visible when any REPORT_*
// key is granted; SENSITIVE_DATA gates columns, not a link). A static lookup table rather than a
// loop over raw strings, so the permission key, nav label, icon, and route all live together.
const NAV_ITEMS = [
  { key: 'MGMT_OVERVIEW', label: 'Overview', path: '/management', icon: LayoutDashboard },
  { key: 'MGMT_STUDENTS', label: 'Students', path: '/management/students', icon: Users },
  { key: 'MGMT_STAFF', label: 'Staff', path: '/management/staff', icon: UserCog },
  { key: 'MGMT_ATTENDANCE', label: 'Attendance', path: '/management/attendance', icon: FileText },
  { key: 'MGMT_SCHEDULE', label: 'Daily Schedule', path: '/management/schedule', icon: CalendarClock },
  { key: 'MGMT_FINANCE', label: 'Finance', path: '/management/finance', icon: DollarSign },
  { key: 'MGMT_EXAMINATIONS', label: 'Examinations', path: '/management/examinations', icon: Award },
  { key: 'MGMT_BOARD_RESULTS', label: 'Board Results', path: '/management/board-results', icon: GraduationCap },
  { key: 'MGMT_NOTIFICATIONS', label: 'Notifications', path: '/management/notifications', icon: Bell },
  { key: 'MGMT_SUBSCRIPTION', label: 'Subscription', path: '/management/subscription', icon: CalendarClock },
  // The one entry that isn't a 1:1 permission match: the Report Centre shows up when ANY report
  // key is granted, and the page itself then lists only the permitted reports.
  { key: 'REPORT_CENTRE', anyOf: REPORT_KEYS, label: 'Report Centre', path: '/management/reports', icon: Download },
];

// The management portal's own layout shell: a flat, short nav list for the read-only
// SCHOOL_MANAGEMENT role. Deliberately NOT built on AppLayout/Sidebar.jsx/Navbar.jsx -- those
// carry mobile sidebar-toggle state, expand/collapse sub-nav groups, and a SchoolModulesProvider
// that are all irrelevant here. Reuses the project's existing layout CSS classes (app-shell,
// sidebar, top-navbar, nav-link, etc. from index.css) for visual consistency, without importing
// any of that JS.
export const ManagementLayout = () => {
  const { logout } = useAuth();
  const location = useLocation();
  const [profile, setProfile] = useState(null);
  const [loading, setLoading] = useState(true);

  useEffect(() => {
    let active = true;
    managementPortalService.getMe()
      .then((res) => {
        if (!active) return;
        if (res.success && res.data) {
          setProfile(res.data);
        }
      })
      .finally(() => {
        if (active) setLoading(false);
      });
    return () => {
      active = false;
    };
  }, []);

  if (loading) {
    return (
      <div className="page-loading" style={{ padding: '2rem', color: 'var(--text-muted)', fontSize: '0.875rem' }}>
        Loading...
      </div>
    );
  }

  const permissions = profile?.permissions || {};
  const visibleItems = NAV_ITEMS.filter((item) =>
    item.anyOf ? item.anyOf.some((key) => permissions[key] === true) : permissions[item.key] === true);

  // /management is the Overview page. If the account was not given Overview but can see other
  // sections, land on the first one it can open instead of an empty Overview.
  const onIndexRoute = location.pathname.replace(/\/+$/, '') === '/management';
  if (onIndexRoute && permissions.MGMT_OVERVIEW !== true && visibleItems.length > 0) {
    return <Navigate to={visibleItems[0].path} replace />;
  }

  return (
    <div className="app-shell">
      <aside className="sidebar open">
        <div className="sidebar-header">
          <div style={{ flex: 1, minWidth: 0 }}>
            <div className="sidebar-brand-text">Management Portal</div>
            <div className="sidebar-brand-sub">{profile?.schoolName || ''}</div>
          </div>
        </div>

        <nav className="sidebar-nav">
          {visibleItems.map(({ key, label, path, icon: Icon }) => (
            <NavLink
              key={key}
              to={path}
              end={path === '/management'}
              className={({ isActive }) => `nav-link ${isActive ? 'active' : ''}`}
            >
              <Icon size={18} />
              <span>{label}</span>
            </NavLink>
          ))}
        </nav>

        <div className="sidebar-footer">
          <div style={{ minWidth: 0, overflow: 'hidden' }}>
            <div
              style={{
                fontSize: '0.8125rem',
                fontWeight: 600,
                color: '#f8fafc',
                whiteSpace: 'nowrap',
                overflow: 'hidden',
                textOverflow: 'ellipsis',
              }}
            >
              {profile?.name || 'Management Account'}
            </div>
            <div style={{ fontSize: '0.6875rem', color: '#94a3b8' }}>{profile?.designation || ''}</div>
          </div>
          <button
            onClick={logout}
            title="Sign out"
            style={{
              background: 'none',
              border: 'none',
              color: '#94a3b8',
              cursor: 'pointer',
              padding: '0.35rem',
              display: 'flex',
              alignItems: 'center',
              borderRadius: 'var(--radius-xs)',
              transition: 'var(--transition)',
            }}
          >
            <LogOut size={16} />
          </button>
        </div>
      </aside>

      <div className="main-content-wrapper">
        <header className="top-navbar">
          <div className="navbar-brand-section">
            <span className="navbar-title" style={{ fontSize: '0.875rem', color: 'var(--text-main)', fontWeight: 650, letterSpacing: '-0.01em' }}>
              {profile?.schoolName || 'School Management Portal'}
            </span>
          </div>
          <div className="navbar-user-section">
            <span className="badge badge-secondary">{profile?.designation || 'Management'}</span>
            <button onClick={logout} className="btn btn-secondary btn-sm" title="Sign Out">
              <LogOut size={14} />
              <span className="logout-label">Logout</span>
            </button>
          </div>
        </header>
        <main className="page-container">
          {visibleItems.length === 0 ? (
            <div className="card" style={{ padding: '1.5rem', maxWidth: '36rem' }}>
              <h1 style={{ fontSize: '1.125rem', fontWeight: 700, color: 'var(--text-main)', marginBottom: '0.5rem' }}>
                No sections enabled yet
              </h1>
              <p style={{ color: 'var(--text-muted)', fontSize: '0.875rem', lineHeight: 1.6, margin: 0 }}>
                Your account is active, but no pages or reports have been turned on for it. Please ask the
                Super Admin to open Management Accounts, choose Permissions for your account, tick the sections
                you should see and save.
              </p>
            </div>
          ) : (
            // Every management page is a lazy chunk. Without this boundary the first click on a
            // menu item suspends with nothing to catch it and React crashes the whole page (the
            // other portals get this boundary from AppLayout).
            <Suspense fallback={<div className="page-loading" style={{ padding: '2rem', color: 'var(--text-muted)', fontSize: '0.875rem' }}>Loading...</div>}>
              <Outlet />
            </Suspense>
          )}
        </main>
      </div>
    </div>
  );
};
