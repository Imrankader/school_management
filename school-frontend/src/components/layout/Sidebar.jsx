import React, { useState } from 'react';
import { NavLink, useLocation } from 'react-router-dom';
import { useAuth } from '../../context/AuthContext';
import { useSchoolModules } from '../../context/SchoolModulesContext';
import { useFeatureToggles } from '../../hooks/useFeatureToggles';
import { Logo } from '../common/Logo';
import {
  LayoutDashboard,
  Users,
  DollarSign,
  LogOut,
  Award,
  FileText,
  Bell,
  BookMarked,
  KeyRound,
  ShieldCheck,
  GraduationCap,
  IdCard,
  Building2,
  CalendarClock,
  Briefcase,
  UserCog,
  Palette,
  ChevronDown,
  X
} from 'lucide-react';

// Expandable sub-nav for a single sidebar item (e.g. Students → All Students, On Leave).
// The parent link itself is not clickable when expanded — clicking the row toggles it.
const NavSubGroup = ({ to, icon: Icon, label, storageKey, active, children }) => {
  const [open, setOpen] = useState(() => {
    try {
      const stored = localStorage.getItem(`sidebar.sub.${storageKey}`);
      return stored === null ? false : stored === 'open';
    } catch {
      return false;
    }
  });

  const isOpen = open || active;

  const toggle = () => {
    const next = !open;
    setOpen(next);
    try {
      localStorage.setItem(`sidebar.sub.${storageKey}`, next ? 'open' : 'closed');
    } catch {}
  };

  return (
    <div>
      <button
        type="button"
        onClick={toggle}
        className={`nav-link${active ? ' active' : ''}`}
        style={{ width: '100%', background: 'none', border: 'none', cursor: 'pointer', display: 'flex', alignItems: 'center', gap: '0.6rem', textAlign: 'left' }}
      >
        <Icon size={18} style={{ flexShrink: 0 }} />
        <span style={{ flex: 1 }}>{label}</span>
        <ChevronDown size={13} style={{ transform: isOpen ? 'rotate(0deg)' : 'rotate(-90deg)', transition: 'transform 0.15s', flexShrink: 0 }} />
      </button>
      {isOpen && (
        <div style={{ marginLeft: '1rem', borderLeft: '1px solid rgba(255,255,255,0.08)', paddingLeft: '0.5rem' }}>
          {children}
        </div>
      )}
    </div>
  );
};

// Collapses a group of nav links under a toggleable header, so the Admin sidebar doesn't stay
// one long flat list as modules get added. Open/closed state is a per-viewer convenience
// (remembered in localStorage), and a group auto-opens when one of its own links is active.
const NavGroup = ({ title, storageKey, active, children }) => {
  const [open, setOpen] = useState(() => {
    try {
      const stored = localStorage.getItem(`sidebar.group.${storageKey}`);
      return stored === null ? true : stored === 'open';
    } catch {
      return true;
    }
  });

  const isOpen = open || active;

  const toggle = () => {
    const next = !open;
    setOpen(next);
    try {
      localStorage.setItem(`sidebar.group.${storageKey}`, next ? 'open' : 'closed');
    } catch {
      // ignore — per-viewer convenience only
    }
  };

  return (
    <div>
      <button
        type="button"
        onClick={toggle}
        className="sidebar-section-title"
        style={{
          display: 'flex',
          alignItems: 'center',
          justifyContent: 'space-between',
          width: '100%',
          background: 'none',
          border: 'none',
          cursor: 'pointer',
          padding: '0.5rem 1rem',
        }}
      >
        <span>{title}</span>
        <ChevronDown size={13} style={{ transform: isOpen ? 'rotate(0deg)' : 'rotate(-90deg)', transition: 'transform 0.15s' }} />
      </button>
      {isOpen && children}
    </div>
  );
};

export const Sidebar = ({ isOpen, onClose }) => {
  const { user, logout, isSuperAdmin, isAdmin, isTeacher, isParent } = useAuth();
  const { isEnabled: isTeacherModuleEnabled } = useFeatureToggles(isTeacher ? 'TEACHER' : null);
  const { isModuleEnabled } = useSchoolModules();
  const location = useLocation();
  const pathStartsWith = (...prefixes) => prefixes.some((p) => location.pathname.startsWith(p));

  const handleLinkClick = () => {
    if (onClose && window.innerWidth <= 768) {
      onClose();
    }
  };

  return (
    <aside className={`sidebar ${isOpen ? 'open' : ''}`}>
      {/* Brand Header */}
      <div className="sidebar-header">
        <Logo size={34} />
        <div style={{ flex: 1, minWidth: 0 }}>
          <div className="sidebar-brand-text">EduCore</div>
          <div className="sidebar-brand-sub">School Management System</div>
        </div>
        {isOpen && (
          <button
            onClick={onClose}
            className="mobile-close-btn"
            style={{
              background: 'none',
              border: 'none',
              color: '#94a3b8',
              cursor: 'pointer',
              display: 'none',
              padding: '4px',
            }}
          >
            <X size={18} />
          </button>
        )}
      </div>

      {/* Navigation Links */}
      <nav className="sidebar-nav">
        {isSuperAdmin && (
          <>
            <div className="sidebar-section-title">Super Admin</div>
            <NavLink
              to="/super-admin"
              end
              onClick={handleLinkClick}
              className={({ isActive }) => `nav-link ${isActive ? 'active' : ''}`}
            >
              <LayoutDashboard size={18} />
              <span>Dashboard</span>
            </NavLink>
            <NavLink
              to="/super-admin/schools"
              onClick={handleLinkClick}
              className={({ isActive }) => `nav-link ${isActive ? 'active' : ''}`}
            >
              <Building2 size={18} />
              <span>Add School</span>
            </NavLink>
            <NavLink
              to="/super-admin/subscription"
              onClick={handleLinkClick}
              className={({ isActive }) => `nav-link ${isActive ? 'active' : ''}`}
            >
              <CalendarClock size={18} />
              <span>Subscription</span>
            </NavLink>
            <NavLink
              to="/super-admin/leave-reasons"
              onClick={handleLinkClick}
              className={({ isActive }) => `nav-link ${isActive ? 'active' : ''}`}
            >
              <BookMarked size={18} />
              <span>Leave Reasons</span>
            </NavLink>
            <NavLink
              to="/super-admin/board-results"
              onClick={handleLinkClick}
              className={({ isActive }) => `nav-link ${isActive ? 'active' : ''}`}
            >
              <GraduationCap size={18} />
              <span>Board Results</span>
            </NavLink>
            <NavLink
              to="/super-admin/management-accounts"
              onClick={handleLinkClick}
              className={({ isActive }) => `nav-link ${isActive ? 'active' : ''}`}
            >
              <UserCog size={18} />
              <span>Management Accounts</span>
            </NavLink>
            <NavLink
              to="/super-admin/owner-accounts"
              onClick={handleLinkClick}
              className={({ isActive }) => `nav-link ${isActive ? 'active' : ''}`}
            >
              <Briefcase size={18} />
              <span>Owner Accounts</span>
            </NavLink>
          </>
        )}

        {isAdmin && (
          <>
            <div className="sidebar-section-title">Administration</div>
            {isModuleEnabled('DASHBOARD') && (
              <NavLink
                to="/admin"
                end
                onClick={handleLinkClick}
                className={({ isActive }) => `nav-link ${isActive ? 'active' : ''}`}
              >
                <LayoutDashboard size={18} />
                <span>Dashboard</span>
              </NavLink>
            )}

            {(isModuleEnabled('STUDENTS') || isModuleEnabled('MARKS') || isModuleEnabled('DAILY_SCHEDULE') || isModuleEnabled('BOARD_RESULTS')) && (
              <NavGroup title="Academics" storageKey="academics" active={pathStartsWith('/admin/students', '/admin/marks', '/admin/daily-schedule', '/admin/board-results')}>
                {isModuleEnabled('STUDENTS') && (
                  <NavSubGroup icon={Users} label="Students" storageKey="students" active={pathStartsWith('/admin/students')}>
                    <NavLink to="/admin/students" end onClick={handleLinkClick} className={({ isActive }) => `nav-link ${isActive ? 'active' : ''}`} style={{ fontSize: '0.875rem' }}>
                      <Users size={15} /><span>All Students</span>
                    </NavLink>
                    <NavLink to="/admin/students/on-leave" onClick={handleLinkClick} className={({ isActive }) => `nav-link ${isActive ? 'active' : ''}`} style={{ fontSize: '0.875rem' }}>
                      <FileText size={15} /><span>On Leave</span>
                    </NavLink>
                  </NavSubGroup>
                )}
                {isModuleEnabled('MARKS') && (
                  <NavLink to="/admin/marks" onClick={handleLinkClick} className={({ isActive }) => `nav-link ${isActive ? 'active' : ''}`}>
                    <Award size={18} /><span>Marks</span>
                  </NavLink>
                )}
                {isModuleEnabled('BOARD_RESULTS') && (
                  <NavLink to="/admin/board-results" onClick={handleLinkClick} className={({ isActive }) => `nav-link ${isActive ? 'active' : ''}`}>
                    <GraduationCap size={18} /><span>Board Results</span>
                  </NavLink>
                )}
                {isModuleEnabled('DAILY_SCHEDULE') && (
                  <NavLink to="/admin/daily-schedule" onClick={handleLinkClick} className={({ isActive }) => `nav-link ${isActive ? 'active' : ''}`}>
                    <CalendarClock size={18} /><span>Daily Schedule</span>
                  </NavLink>
                )}
              </NavGroup>
            )}

            {(isModuleEnabled('BILLING') || isModuleEnabled('SUBSCRIPTION')) && (
              <NavGroup title="Finance" storageKey="finance" active={pathStartsWith('/admin/fees', '/admin/billing', '/admin/subscription')}>
                {isModuleEnabled('BILLING') && (
                  <NavLink to="/admin/fees" onClick={handleLinkClick} className={({ isActive }) => `nav-link ${isActive ? 'active' : ''}`}>
                    <DollarSign size={18} /><span>Billing</span>
                  </NavLink>
                )}
                {isModuleEnabled('SUBSCRIPTION') && (
                  <NavLink to="/admin/subscription" onClick={handleLinkClick} className={({ isActive }) => `nav-link ${isActive ? 'active' : ''}`}>
                    <CalendarClock size={18} /><span>Subscription</span>
                  </NavLink>
                )}
              </NavGroup>
            )}

            {isModuleEnabled('NOTICE') && (
              <NavGroup title="Communication" storageKey="communication" active={pathStartsWith('/admin/notifications')}>
                <NavLink to="/admin/notifications" onClick={handleLinkClick} className={({ isActive }) => `nav-link ${isActive ? 'active' : ''}`}>
                  <Bell size={18} /><span>Notifications</span>
                </NavLink>
              </NavGroup>
            )}

            {(isModuleEnabled('STAFF') || isModuleEnabled('VACANCIES') || isModuleEnabled('MODULE_ACCESS')) && (
              <NavGroup title="Staff" storageKey="staff" active={pathStartsWith('/admin/staff', '/admin/vacancies', '/admin/module-access')}>
                {isModuleEnabled('STAFF') && (
                  <NavSubGroup icon={KeyRound} label="Staff Accounts" storageKey="staff-accounts" active={pathStartsWith('/admin/staff')}>
                    <NavLink to="/admin/staff" end onClick={handleLinkClick} className={({ isActive }) => `nav-link ${isActive ? 'active' : ''}`} style={{ fontSize: '0.875rem' }}>
                      <KeyRound size={15} /><span>All Staff</span>
                    </NavLink>
                    <NavLink to="/admin/staff/on-leave" onClick={handleLinkClick} className={({ isActive }) => `nav-link ${isActive ? 'active' : ''}`} style={{ fontSize: '0.875rem' }}>
                      <FileText size={15} /><span>On Leave</span>
                    </NavLink>
                  </NavSubGroup>
                )}
                {isModuleEnabled('VACANCIES') && (
                  <NavLink to="/admin/vacancies" onClick={handleLinkClick} className={({ isActive }) => `nav-link ${isActive ? 'active' : ''}`}>
                    <Briefcase size={18} /><span>Vacancies</span>
                  </NavLink>
                )}
                {isModuleEnabled('MODULE_ACCESS') && (
                  <NavLink to="/admin/module-access" onClick={handleLinkClick} className={({ isActive }) => `nav-link ${isActive ? 'active' : ''}`}>
                    <ShieldCheck size={18} /><span>Module Access</span>
                  </NavLink>
                )}
              </NavGroup>
            )}

            {(isModuleEnabled('LEAVE_RECORDS') || isModuleEnabled('LEAVE_REASONS') || isModuleEnabled('ID_CARDS')) && (
              <NavGroup title="Records" storageKey="records" active={pathStartsWith('/admin/leave', '/admin/id-cards')}>
                {isModuleEnabled('LEAVE_RECORDS') && (
                  <NavLink to="/admin/leave" onClick={handleLinkClick} className={({ isActive }) => `nav-link ${isActive ? 'active' : ''}`}>
                    <FileText size={18} /><span>Leave Records</span>
                  </NavLink>
                )}
                {isModuleEnabled('LEAVE_REASONS') && (
                  <NavLink to="/admin/leave-reasons" onClick={handleLinkClick} className={({ isActive }) => `nav-link ${isActive ? 'active' : ''}`}>
                    <BookMarked size={18} /><span>Leave Reasons</span>
                  </NavLink>
                )}
                {isModuleEnabled('ID_CARDS') && (
                  <NavLink to="/admin/id-cards" onClick={handleLinkClick} className={({ isActive }) => `nav-link ${isActive ? 'active' : ''}`}>
                    <IdCard size={18} /><span>ID Cards</span>
                  </NavLink>
                )}
              </NavGroup>
            )}

            <NavGroup title="Settings" storageKey="settings" active={pathStartsWith('/admin/appearance')}>
              <NavLink to="/admin/appearance" onClick={handleLinkClick} className={({ isActive }) => `nav-link ${isActive ? 'active' : ''}`}>
                <Palette size={18} /><span>Appearance</span>
              </NavLink>
            </NavGroup>
          </>
        )}

        {isTeacher && (
          <>
            <div className="sidebar-section-title">Teacher Portal</div>
            <NavLink
              to="/teacher"
              end
              onClick={handleLinkClick}
              className={({ isActive }) => `nav-link ${isActive ? 'active' : ''}`}
            >
              <LayoutDashboard size={18} />
              <span>Dashboard & Homework</span>
            </NavLink>
            {isTeacherModuleEnabled('LEAVE') && (
              <NavLink
                to="/teacher/leave"
                onClick={handleLinkClick}
                className={({ isActive }) => `nav-link ${isActive ? 'active' : ''}`}
              >
                <FileText size={18} />
                <span>Leave Records</span>
              </NavLink>
            )}
          </>
        )}

        {isParent && (
          <>
            <div className="sidebar-section-title">Parent Portal</div>
            <NavLink
              to="/parent"
              end
              onClick={handleLinkClick}
              className={({ isActive }) => `nav-link ${isActive ? 'active' : ''}`}
            >
              <LayoutDashboard size={18} />
              <span>Student Overview</span>
            </NavLink>
          </>
        )}
      </nav>

      {/* Footer Profile & Logout */}
      <div className="sidebar-footer">
        <div style={{ display: 'flex', alignItems: 'center', gap: '0.65rem', minWidth: 0 }}>
          <div
            style={{
              width: '34px',
              height: '34px',
              borderRadius: '11px',
              backgroundColor: 'rgba(255,255,255,0.1)',
              display: 'flex',
              alignItems: 'center',
              justifyContent: 'center',
              fontSize: '0.85rem',
              fontWeight: '700',
              color: '#f4cb6a',
              flexShrink: 0,
            }}
          >
            {(user?.name?.[0] || user?.email?.[0] || 'U').toUpperCase()}
          </div>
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
              {user?.name || user?.email || 'User'}
            </div>
            <div style={{ fontSize: '0.6875rem', color: '#94a3b8' }}>{user?.role}</div>
          </div>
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
          onMouseEnter={(e) => (e.currentTarget.style.color = '#ef4444')}
          onMouseLeave={(e) => (e.currentTarget.style.color = '#94a3b8')}
        >
          <LogOut size={16} />
        </button>
      </div>
    </aside>
  );
};