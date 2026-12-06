import React, { useEffect, useState } from 'react';
import { Users, UserCog, FileText, Briefcase, GraduationCap, Cake } from 'lucide-react';
import { managementPortalService } from '../../services/managementPortalService';

const birthdayLabel = (daysUntil) => {
  if (daysUntil === 0) return 'Today';
  if (daysUntil === 1) return 'Tomorrow';
  return `In ${daysUntil} days`;
};

// The management portal's Overview/dashboard page. Renders one stat-card per non-null field of
// ManagementDashboardDTO -- every field is independently null (never a fabricated 0/[]) when its
// gating MGMT_* permission isn't granted, so omitting the tile for a null field is the whole of
// the permission-gating logic here; the backend has already decided what this account may see.
export const ManagementOverviewPage = () => {
  const [dashboard, setDashboard] = useState(null);
  const [loading, setLoading] = useState(true);

  useEffect(() => {
    let active = true;
    managementPortalService.getDashboard()
      .then((res) => {
        if (!active) return;
        if (res.success && res.data) {
          setDashboard(res.data);
        }
      })
      .catch(() => {
        // MGMT_OVERVIEW not granted (403) or a transient failure -- dashboard stays null and no
        // tiles render. (ManagementLayout redirects accounts without Overview to another page and
        // shows the "no sections enabled" message to accounts with no permissions at all.)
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

  const {
    totalStudents = null,
    totalStaff = null,
    studentsOnLeaveToday = null,
    staffOnLeaveToday = null,
    upcomingExam = null,
    upcomingBirthdays = null,
  } = dashboard || {};

  return (
    <div>
      <section style={{ marginBottom: '1.5rem' }}>
        <h1 style={{ fontSize: '1.25rem', fontWeight: 700, color: 'var(--text-main)' }}>Overview</h1>
      </section>

      <div className="stat-grid">
        {totalStudents !== null && (
          <div className="stat-card">
            <div>
              <div className="stat-label">Students</div>
              <div className="stat-value">{totalStudents.toLocaleString('en-IN')}</div>
              <div className="stat-subtext">Active enrolled students</div>
            </div>
            <div className="stat-icon indigo"><Users size={20} /></div>
          </div>
        )}

        {totalStaff !== null && (
          <div className="stat-card">
            <div>
              <div className="stat-label">Staff</div>
              <div className="stat-value">{totalStaff.toLocaleString('en-IN')}</div>
              <div className="stat-subtext">Total staff on record</div>
            </div>
            <div className="stat-icon emerald"><UserCog size={20} /></div>
          </div>
        )}

        {studentsOnLeaveToday !== null && (
          <div className="stat-card">
            <div>
              <div className="stat-label">Students on leave today</div>
              <div className="stat-value">{studentsOnLeaveToday.toLocaleString('en-IN')}</div>
              <div className="stat-subtext">Marked on leave for today</div>
            </div>
            <div className="stat-icon amber"><FileText size={20} /></div>
          </div>
        )}

        {staffOnLeaveToday !== null && (
          <div className="stat-card">
            <div>
              <div className="stat-label">Staff on leave today</div>
              <div className="stat-value">{staffOnLeaveToday.toLocaleString('en-IN')}</div>
              <div className="stat-subtext">Marked on leave for today</div>
            </div>
            <div className="stat-icon rose"><Briefcase size={20} /></div>
          </div>
        )}

        {upcomingExam !== null && (
          <div className="stat-card">
            <div>
              <div className="stat-label">Upcoming exam</div>
              <div className="stat-value" style={{ fontSize: '1.125rem' }}>{upcomingExam.name}</div>
              <div className="stat-subtext">{upcomingExam.examDate}</div>
            </div>
            <div className="stat-icon indigo"><GraduationCap size={20} /></div>
          </div>
        )}
      </div>

      {upcomingBirthdays !== null && (
        <section style={{ marginTop: '1.5rem' }}>
          <h2 style={{ fontSize: '1rem', fontWeight: 650, color: 'var(--text-main)', marginBottom: '0.75rem', display: 'flex', alignItems: 'center', gap: '0.4rem' }}>
            <Cake size={16} /> Upcoming Birthdays
          </h2>
          {upcomingBirthdays.length === 0 ? (
            <div style={{ color: 'var(--text-muted)', fontSize: '0.875rem' }}>No birthdays today or tomorrow</div>
          ) : (
            <ul style={{ listStyle: 'none', padding: 0, margin: 0, display: 'flex', flexDirection: 'column', gap: '0.5rem' }}>
              {upcomingBirthdays.map((entry, idx) => (
                <li
                  key={`${entry.name}-${idx}`}
                  style={{
                    display: 'flex',
                    justifyContent: 'space-between',
                    fontSize: '0.875rem',
                    padding: '0.5rem 0.75rem',
                    borderRadius: 'var(--radius-xs)',
                    background: 'var(--surface-alt, rgba(0,0,0,0.03))',
                  }}
                >
                  <span>{entry.name} <span style={{ color: 'var(--text-muted)' }}>({entry.kind})</span></span>
                  <span style={{ fontWeight: 600 }}>{birthdayLabel(entry.daysUntil)}</span>
                </li>
              ))}
            </ul>
          )}
        </section>
      )}
    </div>
  );
};
