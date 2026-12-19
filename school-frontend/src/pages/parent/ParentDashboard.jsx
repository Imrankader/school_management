import React, { useState, useEffect, useMemo } from 'react';
import { useAuth } from '../../context/AuthContext';
import { useToast } from '../../context/ToastContext';
import { studentService } from '../../services/studentService';
import { feeService } from '../../services/feeService';
import { academicService } from '../../services/academicService';
import { leaveService } from '../../services/leaveService';
import { notificationService } from '../../services/notificationService';
import { homeworkService } from '../../services/homeworkService';
import { scheduleService } from '../../services/scheduleService';
import { StudentPhoto, MissingPhotoAlert } from '../../components/common/StudentPhoto';
import { ScheduleUpdates } from '../../components/schedule/ScheduleUpdates';
import { ClassBirthdays } from '../../components/parent/ClassBirthdays';
import {
  ResponsiveContainer,
  ComposedChart,
  Bar,
  Line,
  XAxis,
  YAxis,
  CartesianGrid,
  Tooltip,
  ReferenceLine,
  Cell,
} from 'recharts';
import { useFeatureToggles } from '../../hooks/useFeatureToggles';
import { BoardResultsView } from '../../components/common/BoardResultsView';
import { SESSION_OPTIONS } from '../../utils/sessionOptions';
import { TOTAL_SUBJECT, buildTotalRows, isTotalSubject } from '../../utils/totalMarks';
import { primaryMobile, alternativeMobiles } from '../../utils/parentContacts';
import {
  User,
  DollarSign,
  Award,
  FileText,
  Bell,
  CheckCircle2,
  AlertCircle,
  UserX,
  Send,
  Calendar,
  Clock,
  ArrowRight,
  BookOpen,
  CreditCard,
  RotateCcw,
  GraduationCap,
  CalendarDays,
} from 'lucide-react';

const TABS = [
  { id: 'overview', label: 'Overview', icon: User },
  { id: 'notifications', label: 'Notifications', icon: Bell },
  { id: 'fees', label: 'Fees', icon: DollarSign },
  { id: 'marks', label: 'Marks', icon: Award },
  { id: 'leave', label: 'Leave', icon: FileText },
  { id: 'schedule', label: 'Daily Schedule', icon: CalendarDays },
  { id: 'board_results', label: 'Board Results', icon: GraduationCap },
];

// A due date is the one thing a parent scans for first — show how urgent it is, not just what it is.
const getUrgency = (dueDate) => {
  if (!dueDate) return { label: 'No due date', tone: 'secondary' };
  const today = new Date(new Date().toDateString());
  const due = new Date(dueDate);
  const days = Math.round((due - today) / 86400000);
  if (days < 0) return { label: `Overdue by ${Math.abs(days)}d`, tone: 'danger' };
  if (days === 0) return { label: 'Due today', tone: 'warning' };
  if (days === 1) return { label: 'Due tomorrow', tone: 'warning' };
  if (days <= 7) return { label: `Due in ${days}d`, tone: 'primary' };
  return { label: `Due in ${days}d`, tone: 'secondary' };
};

export const ParentDashboard = () => {
  const { user } = useAuth();
  const { addToast } = useToast();
  const { isEnabled, loading: togglesLoading } = useFeatureToggles('PARENT');

  const [activeTab, setActiveTab] = useState('overview');
  const [child, setChild] = useState(null);
  const [fees, setFees] = useState([]);
  const [payments, setPayments] = useState([]);
  const [loadingPayments, setLoadingPayments] = useState(false);
  const [paymentsFromDate, setPaymentsFromDate] = useState('');
  const [paymentsToDate, setPaymentsToDate] = useState('');
  const [marks, setMarks] = useState([]);
  const [boardResults, setBoardResults] = useState([]);
  const [leaveRequests, setLeaveRequests] = useState([]);
  const [leaveReasons, setLeaveReasons] = useState([]);
  const [notifications, setNotifications] = useState([]);
  const [homework, setHomework] = useState([]);
  const [loading, setLoading] = useState(true);

  // Leave form state
  const [leaveForm, setLeaveForm] = useState({ startDate: '', session: '', selectedReasonId: '', customReason: '' });
  const [submittingLeave, setSubmittingLeave] = useState(false);

  const parentId = user?.userId;
  const studentId = user?.studentId;

  useEffect(() => {
    if (studentId) {
      loadAllData();
    } else {
      setLoading(false);
    }
  }, [studentId]);

  // Payment history, with its own date filter — reloads whenever the student or the filter changes.
  useEffect(() => {
    if (!studentId) return;
    loadPayments();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [studentId, paymentsFromDate, paymentsToDate]);

  const loadPayments = async () => {
    try {
      setLoadingPayments(true);
      const res = await feeService.getPaymentsByStudent(studentId, paymentsFromDate, paymentsToDate);
      if (res && res.success && Array.isArray(res.data)) {
        setPayments(res.data);
      } else if (Array.isArray(res)) {
        setPayments(res);
      } else {
        setPayments([]);
      }
    } catch (err) {
      console.error('Failed to load payment history:', err);
      setPayments([]);
    } finally {
      setLoadingPayments(false);
    }
  };

  // 'overview' is always available (it's the home tab); fall back to it if the
  // current tab gets disabled by the admin.
  useEffect(() => {
    if (togglesLoading || activeTab === 'overview') return;
    if (!isEnabled(activeTab.toUpperCase())) setActiveTab('overview');
  }, [togglesLoading, isEnabled, activeTab]);

  const loadAllData = async () => {
    setLoading(true);
    try {
      let studentRecord = null;
      try {
        const stuRes = await studentService.getStudentById(studentId);
        if (stuRes.success && stuRes.data) {
          studentRecord = stuRes.data;
          setChild(stuRes.data);
        }
      } catch (e) {
        console.error('Student load failed', e);
      }

      const [feeRes, mrkRes, lvRes, notifRes, hwRes, boardRes] = await Promise.allSettled([
        feeService.getFeesByStudent(studentId),
        academicService.getMarksByStudent(studentId),
        leaveService.getMyLeave(),
        notificationService.getMyNotifications(studentRecord?.className),
        studentRecord?.className ? homeworkService.getByClass(studentRecord.className) : Promise.resolve(null),
        academicService.getBoardResults(),
      ]);

      if (feeRes.status === 'fulfilled' && feeRes.value?.data) setFees(feeRes.value.data);
      if (mrkRes.status === 'fulfilled' && mrkRes.value?.data) setMarks(mrkRes.value.data);
      if (lvRes.status === 'fulfilled' && lvRes.value?.data) setLeaveRequests(lvRes.value.data || []);
      if (boardRes.status === 'fulfilled' && boardRes.value?.data) setBoardResults(boardRes.value.data || []);
      if (notifRes.status === 'fulfilled' && notifRes.value?.data) setNotifications(notifRes.value.data || []);
      if (hwRes.status === 'fulfilled' && hwRes.value?.data) {
        // Section-specific homework only reaches that section; class-wide homework (no section set) reaches everyone.
        const mySection = (studentRecord?.section || '').trim().toLowerCase();
        const relevant = hwRes.value.data.filter((h) => !h.section || h.section.trim().toLowerCase() === mySection);
        relevant.sort((a, b) => new Date(a.dueDate || 0) - new Date(b.dueDate || 0));
        setHomework(relevant);
      }

      // Load active predefined leave reasons
      try {
        const reasonRes = await leaveService.getActiveReasons();
        if (reasonRes.success && reasonRes.data) setLeaveReasons(reasonRes.data);
      } catch (e) {
        console.error('Failed to load leave reasons', e);
      }
    } catch (err) {
      console.error('Failed to load parent overview', err);
    } finally {
      setLoading(false);
    }
  };

  const handleSubmitLeave = async (e) => {
    e.preventDefault();
    if (!leaveForm.startDate) {
      addToast('Start date is required', 'warning');
      return;
    }
    if (!leaveForm.session) {
      addToast('Please select the session', 'warning');
      return;
    }
    // Determine final reason text
    let reasonText = '';
    if (leaveForm.selectedReasonId === 'OTHER') {
      if (!leaveForm.customReason.trim()) {
        addToast('Please enter a custom reason', 'warning');
        return;
      }
      reasonText = leaveForm.customReason.trim();
    } else if (leaveForm.selectedReasonId) {
      const found = leaveReasons.find((r) => String(r.id) === String(leaveForm.selectedReasonId));
      reasonText = found ? `${found.englishReason} / ${found.tamilMeaning}` : '';
    }
    if (!reasonText) {
      addToast('Please select or enter a reason', 'warning');
      return;
    }

    setSubmittingLeave(true);
    try {
      const payload = {
        startDate: leaveForm.startDate,
        leaveDate: leaveForm.startDate,
        session: leaveForm.session,
        reason: reasonText,
      };
      const res = await leaveService.submit(payload);
      if (res.success) {
        addToast('Leave recorded successfully.', 'success');
        setLeaveForm({ startDate: '', session: '', selectedReasonId: '', customReason: '' });
        const lvRes = await leaveService.getMyLeave();
        if (lvRes.success && lvRes.data) setLeaveRequests(lvRes.data);
      } else {
        addToast(res.message || 'Failed to submit leave', 'error');
      }
    } catch (err) {
      addToast(err.response?.data?.message || 'Failed to submit leave request', 'error');
    } finally {
      setSubmittingLeave(false);
    }
  };

  // Computations
  const totalBilled = fees.reduce((acc, f) => acc + parseFloat(f.totalAmount || 0), 0);
  const totalPaid = fees.reduce((acc, f) => acc + parseFloat(f.paidAmount || 0), 0);
  const totalPending = fees.reduce((acc, f) => acc + parseFloat(f.pendingAmount || 0), 0);

  // Absent entries (grade "AB") are stored with 0 marks; they must not pull the average down
  // A Total is never mixed in with subjects: it only shows when picked in the Subject filter.
  const subjectMarks = marks.filter((m) => !isTotalSubject(m));
  const gradedMarks = subjectMarks.filter((m) => m.grade !== 'AB' && m.marksObtained !== null && m.marksObtained !== undefined && !isNaN(m.marksObtained));
  const examsEvaluated = new Set(gradedMarks.map((m) => m.examName || m.examId)).size;
  const avgScore = gradedMarks.length > 0
    ? (gradedMarks.reduce((acc, m) => acc + (Number(m.marksObtained) / (Number(m.maxMarks) || 100)) * 100, 0) / gradedMarks.length).toFixed(1)
    : '—';

  const overdueHomeworkCount = useMemo(
    () => homework.filter((h) => h.dueDate && new Date(h.dueDate) < new Date(new Date().toDateString())).length,
    [homework]
  );

  // School-wide broadcasts (admin sent, no specific student target)
  const schoolAlerts = useMemo(() => notifications.filter((n) => !n.targetStudentId), [notifications]);
  // Leave-related alerts (admin recorded leave for this student)
  const leaveNotifs = useMemo(() => notifications.filter((n) => !!n.targetStudentId), [notifications]);

  // Marks filter state
  const [marksFilterExam, setMarksFilterExam] = useState('');
  const [marksFilterSubject, setMarksFilterSubject] = useState('');

  const examOptions = useMemo(() => [...new Set(marks.map((m) => m.examName).filter(Boolean))].sort(), [marks]);
  const subjectOptions = useMemo(() => [...new Set(marks.filter((m) => !isTotalSubject(m)).map((m) => m.subjectName).filter(Boolean))].sort(), [marks]);

  const filteredMarks = useMemo(() => {
    const subjects = marks.filter((m) => !isTotalSubject(m));
    // "Total" = one row per exam, the sum of that exam's subject marks.
    const rows = marksFilterSubject === TOTAL_SUBJECT
      ? buildTotalRows(subjects)
      : subjects.filter((m) => !marksFilterSubject || m.subjectName === marksFilterSubject);
    return rows.filter((m) => !marksFilterExam || m.examName === marksFilterExam);
  }, [marks, marksFilterExam, marksFilterSubject]);

  // Chart data follows the same filters as the table — picking a subject shows its trend across
  // exams; picking an exam shows that exam's subjects; otherwise every graded entry is plotted.
  const chartData = useMemo(() => filteredMarks
    .filter((m) => m.grade !== 'AB' && m.marksObtained !== null && m.marksObtained !== undefined && !isNaN(m.marksObtained))
    .map((m) => {
      const max = Number(m.maxMarks) || 100;
      const pct = Math.round((Number(m.marksObtained) / max) * 100);
      const label = marksFilterSubject && !marksFilterExam ? m.examName : m.subjectName;
      return {
        label,
        pct,
        marksObtained: Number(m.marksObtained),
        maxMarks: max,
        grade: m.grade,
        examName: m.examName,
        subjectName: m.subjectName,
      };
    }), [filteredMarks, marksFilterSubject, marksFilterExam]);

  const chartAvgPct = useMemo(
    () => (chartData.length ? Math.round(chartData.reduce((acc, d) => acc + d.pct, 0) / chartData.length) : 0),
    [chartData]
  );

  const barColor = (pct) => (pct >= 80 ? 'var(--success)' : pct >= 50 ? 'var(--warning)' : 'var(--danger)');

  const MarksChartTooltip = ({ active, payload }) => {
    if (!active || !payload || !payload.length) return null;
    const d = payload[0].payload;
    return (
      <div style={{ background: 'var(--bg-main)', border: '1px solid var(--border-subtle)', borderRadius: 'var(--radius-sm)', padding: '0.6rem 0.8rem', boxShadow: '0 4px 14px rgba(0,0,0,0.12)' }}>
        <div style={{ fontWeight: 700, fontSize: '0.825rem', marginBottom: '0.2rem' }}>{d.subjectName}</div>
        <div style={{ fontSize: '0.75rem', color: 'var(--text-muted)', marginBottom: '0.3rem' }}>{d.examName}</div>
        <div style={{ fontSize: '0.8rem' }}>{d.marksObtained} / {d.maxMarks} &nbsp;•&nbsp; <strong>{d.pct}%</strong> &nbsp;•&nbsp; Grade {d.grade || '—'}</div>
      </div>
    );
  };

  // Daily Schedule tab
  const [schedule, setSchedule] = useState([]);
  const [scheduleLoading, setScheduleLoading] = useState(false);
  const [scheduleDate, setScheduleDate] = useState('');

  useEffect(() => {
    if (activeTab === 'schedule' && child) {
      loadSchedule();
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [activeTab, child, scheduleDate]);

  const loadSchedule = async () => {
    setScheduleLoading(true);
    try {
      const res = await scheduleService.getForClass(child.className, child.section || undefined, scheduleDate || undefined);
      setSchedule(res.success && res.data ? res.data : []);
    } catch {
      setSchedule([]);
    } finally {
      setScheduleLoading(false);
    }
  };

  const getChildName = (c) => c?.name || `${c?.firstName || ''} ${c?.lastName || ''}`.trim() || 'Student';
  const getAdmissionNo = (c) => c?.admissionNumber || c?.rollNumber || 'N/A';

  const formatDate = (dateStr) => {
    if (!dateStr) return '—';
    try {
      return new Date(dateStr).toLocaleDateString('en-IN', { day: '2-digit', month: 'short', year: 'numeric' });
    } catch {
      return dateStr;
    }
  };

  if (loading) {
    return (
      <div style={{ padding: '3rem', textAlign: 'center', color: 'var(--text-muted)' }}>
        Loading parent portal...
      </div>
    );
  }

  if (!child) {
    return (
      <div>
        <div className="page-header">
          <h1 className="page-title">Parent Portal</h1>
        </div>
        <div className="card" style={{ padding: '3rem', textAlign: 'center' }}>
          <UserX size={48} style={{ color: 'var(--text-muted)', marginBottom: '1rem' }} />
          <h3>No Student Linked</h3>
          <p style={{ color: 'var(--text-muted)', marginTop: '0.5rem' }}>
            No student record is linked to your parent account (ID #{parentId}).
          </p>
          <p style={{ color: 'var(--text-muted)', fontSize: '0.875rem', marginTop: '0.25rem' }}>
            Please contact the school administrator to verify your student enrollment.
          </p>
        </div>
      </div>
    );
  }

  return (
    <div>
      {/* Header */}
      <div className="page-header" style={{ marginBottom: '1.25rem' }}>
        <div>
          <h1 className="page-title">Parent Portal</h1>
          <p className="page-subtitle" style={{ fontSize: '0.875rem', color: 'var(--text-secondary)' }}>
            Viewing: <strong style={{ color: 'var(--text-main)' }}>{getChildName(child)}</strong> &nbsp;|&nbsp; Admission #{getAdmissionNo(child)} &nbsp;|&nbsp; {child.className} {child.section ? `(${child.section})` : ''}
          </p>
        </div>
      </div>

      {/* Navigation Tabs */}
      <div style={{ display: 'flex', gap: '0.25rem', marginBottom: '1.5rem', flexWrap: 'wrap', borderBottom: '1px solid var(--border-subtle)' }}>
        {TABS.filter(({ id }) => id === 'overview' || isEnabled(id.toUpperCase())).map(({ id, label, icon: Icon }) => (
          <button
            key={id}
            onClick={() => setActiveTab(id)}
            style={{
              display: 'flex',
              alignItems: 'center',
              gap: '0.45rem',
              padding: '0.65rem 1.1rem',
              border: 'none',
              cursor: 'pointer',
              background: activeTab === id ? 'var(--primary)' : 'transparent',
              color: activeTab === id ? '#ffffff' : 'var(--text-muted)',
              borderRadius: 'var(--radius-sm) var(--radius-sm) 0 0',
              fontWeight: activeTab === id ? 600 : 500,
              fontSize: '0.85rem',
              transition: 'var(--transition)',
            }}
          >
            <Icon size={15} />
            <span>{label}</span>
          </button>
        ))}
      </div>

      {/* ========================================================================= */}
      {/* TAB 1: OVERVIEW */}
      {/* ========================================================================= */}
      {activeTab === 'overview' && (
        <div>
          {isEnabled('BIRTHDAYS') && <ClassBirthdays childName={getChildName(child)} reloadKey={child?.id} />}

          {/* Student Profile Card */}
          <div className="card">
            <div className="card-header">
              <h3 className="card-title">Student Profile</h3>
              <span className={`badge ${child.isActive !== false ? 'badge-success' : 'badge-danger'}`}>
                {child.isActive !== false ? 'ACTIVE STUDENT' : 'INACTIVE'}
              </span>
            </div>
            <div className="card-body">
              <div style={{ marginBottom: '0.85rem' }}>
                <MissingPhotoAlert student={child} message="Your child's photo has not been uploaded yet. Please contact the school." />
              </div>
              <div style={{ display: 'flex', gap: '1.25rem', alignItems: 'flex-start', flexWrap: 'wrap' }}>
              <StudentPhoto student={{ ...child, name: getChildName(child) }} size={112} />
              <div style={{ flex: '1 1 300px', display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(200px, 1fr))', gap: '0.85rem' }}>
                {[
                  ['Student Name', getChildName(child)],
                  ['Admission Number', getAdmissionNo(child)],
                  ['Class & Section', `${child.className || '—'} ${child.section ? `(${child.section})` : ''}`],
                  ['Date of Birth', child.dateOfBirth || '—'],
                  ['Gender', child.gender || '—'],
                  ['Blood Group', child.bloodGroup || '—'],
                  ['Father Name', child.fatherName || '—'],
                  ['Mother Name', child.motherName || '—'],
                  ['Parent Mobile', primaryMobile(child) || '—'],
                  ['Alternative Mobile', alternativeMobiles(child) || 'Not entered'],
                  ['Joining Date', child.joiningDate || '—'],
                ].map(([label, val]) => (
                  <div key={label} style={{ padding: '0.65rem 0.85rem', background: 'var(--bg-main)', borderRadius: 'var(--radius-sm)' }}>
                    <div style={{ fontSize: '0.725rem', color: 'var(--text-muted)', marginBottom: '2px' }}>{label}</div>
                    <div style={{ fontSize: '0.875rem', fontWeight: 600, color: 'var(--text-main)' }}>{val}</div>
                  </div>
                ))}
              </div>
              </div>
            </div>
          </div>
        </div>
      )}

      {/* ========================================================================= */}
      {/* TAB: HOMEWORK */}
      {/* ========================================================================= */}
      {activeTab === 'homework' && isEnabled('HOMEWORK') && (
        <div className="card">
          <div className="card-header">
            <div>
              <h3 className="card-title">Homework</h3>
              <p style={{ fontSize: '0.75rem', color: 'var(--text-muted)', margin: 0 }}>
                Assignments for {child.className}{child.section ? ` (${child.section})` : ''}, soonest due date first
              </p>
            </div>
            {overdueHomeworkCount > 0 && (
              <span className="badge badge-danger">{overdueHomeworkCount} overdue</span>
            )}
          </div>
          <div className="card-body">
            {homework.length === 0 ? (
              <div style={{ textAlign: 'center', color: 'var(--text-muted)', padding: '3rem 1.5rem' }}>
                <BookOpen size={32} style={{ opacity: 0.35, display: 'block', margin: '0 auto 0.5rem' }} />
                No homework assigned yet — check back after class.
              </div>
            ) : (
              <div style={{ display: 'flex', flexDirection: 'column', gap: '0.75rem' }}>
                {homework.map((h) => {
                  const urgency = getUrgency(h.dueDate);
                  return (
                    <div
                      key={h.id}
                      style={{
                        padding: '1rem',
                        background: 'var(--bg-main)',
                        border: '1px solid var(--border-subtle)',
                        borderLeft: `3px solid var(--${urgency.tone === 'secondary' ? 'text-muted' : urgency.tone})`,
                        borderRadius: 'var(--radius-sm)',
                      }}
                    >
                      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'flex-start', gap: '0.75rem', marginBottom: '0.4rem' }}>
                        <span style={{ fontSize: '0.95rem', fontWeight: 700, color: 'var(--text-main)' }}>{h.title}</span>
                        <span className={`badge badge-${urgency.tone}`} style={{ display: 'inline-flex', alignItems: 'center', gap: '0.3rem', whiteSpace: 'nowrap', flexShrink: 0 }}>
                          <Calendar size={11} /> {urgency.label}
                        </span>
                      </div>
                      {h.description && (
                        <div style={{ fontSize: '0.875rem', color: 'var(--text-secondary)', lineHeight: 1.5, whiteSpace: 'pre-wrap' }}>
                          {h.description}
                        </div>
                      )}
                      <div style={{ fontSize: '0.75rem', color: 'var(--text-muted)', marginTop: '0.5rem' }}>
                        Due {formatDate(h.dueDate)}
                      </div>
                    </div>
                  );
                })}
              </div>
            )}
          </div>
        </div>
      )}

      {/* ========================================================================= */}
      {/* TAB 2: FEES */}
      {/* ========================================================================= */}
      {activeTab === 'fees' && isEnabled('FEES') && (
        <div className="card">
          <div className="card-header">
            <div>
              <h3 className="card-title">Fee Records & Invoices</h3>
              <p style={{ fontSize: '0.75rem', color: 'var(--text-muted)', margin: 0 }}>
                Academic invoices, installments paid, and balance due
              </p>
            </div>
            <span className={`badge ${totalPending > 0 ? 'badge-warning' : 'badge-success'}`}>
              Outstanding: ₹{totalPending.toLocaleString()}
            </span>
          </div>
          <div className="table-container" style={{ border: 'none', borderRadius: 0 }}>
            <table className="table">
              <thead>
                <tr>
                  <th>Academic Year</th>
                  <th>Fee Description</th>
                  <th>Total Billed</th>
                  <th>Paid Amount</th>
                  <th>Outstanding</th>
                  <th>Due Date</th>
                  <th style={{ textAlign: 'center' }}>Payment Status</th>
                </tr>
              </thead>
              <tbody>
                {fees.length === 0 ? (
                  <tr>
                    <td colSpan="7" style={{ textAlign: 'center', color: 'var(--text-muted)', padding: '3rem 1.5rem' }}>
                      <DollarSign size={32} style={{ opacity: 0.35, display: 'block', margin: '0 auto 0.5rem' }} />
                      No billing records found for this student.
                    </td>
                  </tr>
                ) : (
                  fees.map((fee) => (
                    <tr key={fee.id}>
                      <td style={{ fontWeight: 600 }}>{fee.academicYear || '2026-2027'}</td>
                      <td>{fee.remarks || fee.feeCategory || 'Tuition & Academic Term Fee'}</td>
                      <td style={{ fontWeight: 600 }}>₹{Number(fee.totalAmount || 0).toLocaleString()}</td>
                      <td style={{ color: 'var(--success)', fontWeight: 600 }}>₹{Number(fee.paidAmount || 0).toLocaleString()}</td>
                      <td style={{ color: Number(fee.pendingAmount || 0) > 0 ? 'var(--danger)' : 'var(--text-main)', fontWeight: 700 }}>
                        ₹{Number(fee.pendingAmount || 0).toLocaleString()}
                      </td>
                      <td style={{ fontSize: '0.8125rem', color: 'var(--text-muted)' }}>
                        {formatDate(fee.dueDate)}
                      </td>
                      <td style={{ textAlign: 'center' }}>
                        <span className={`badge ${Number(fee.pendingAmount || 0) === 0 ? 'badge-success' : Number(fee.paidAmount || 0) > 0 ? 'badge-warning' : 'badge-danger'}`}>
                          {Number(fee.pendingAmount || 0) === 0 ? 'PAID' : Number(fee.paidAmount || 0) > 0 ? 'PARTIAL' : 'PENDING'}
                        </span>
                      </td>
                    </tr>
                  ))
                )}
              </tbody>
            </table>
          </div>
        </div>
      )}

      {/* Payment History — last transaction + date-filterable transaction list */}
      {activeTab === 'fees' && isEnabled('FEES') && (
        <div className="card" style={{ marginTop: '1.25rem' }}>
          <div className="card-header" style={{ flexWrap: 'wrap', gap: '0.5rem' }}>
            <div>
              <h3 className="card-title" style={{ display: 'flex', alignItems: 'center', gap: '0.5rem' }}>
                <CreditCard size={17} style={{ color: '#047857' }} />
                Payment History
              </h3>
              <p style={{ fontSize: '0.75rem', color: 'var(--text-muted)', margin: 0 }}>
                {payments.length > 0
                  ? `Last transaction: ₹${Number(payments[0].amountPaid || 0).toLocaleString()} on ${formatDate(payments[0].paymentDate)}`
                  : 'Every payment recorded against this student'}
              </p>
            </div>
            <div style={{ display: 'flex', alignItems: 'center', gap: '0.5rem', flexWrap: 'wrap' }}>
              <input
                type="date"
                className="form-input"
                value={paymentsFromDate}
                max={paymentsToDate || undefined}
                onChange={(e) => setPaymentsFromDate(e.target.value)}
                title="From date"
                style={{ height: '34px', fontSize: '0.8rem', padding: '0 0.5rem' }}
              />
              <span style={{ fontSize: '0.8rem', color: 'var(--text-muted)' }}>to</span>
              <input
                type="date"
                className="form-input"
                value={paymentsToDate}
                min={paymentsFromDate || undefined}
                onChange={(e) => setPaymentsToDate(e.target.value)}
                title="To date"
                style={{ height: '34px', fontSize: '0.8rem', padding: '0 0.5rem' }}
              />
              {(paymentsFromDate || paymentsToDate) && (
                <button
                  type="button"
                  className="btn btn-secondary btn-sm"
                  onClick={() => { setPaymentsFromDate(''); setPaymentsToDate(''); }}
                >
                  Clear
                </button>
              )}
              <button
                type="button"
                className="btn btn-secondary btn-sm"
                onClick={loadPayments}
                disabled={loadingPayments}
                title="Refresh"
              >
                <RotateCcw size={13} className={loadingPayments ? 'animate-spin' : ''} />
              </button>
            </div>
          </div>
          <div className="table-container" style={{ border: 'none', borderRadius: 0 }}>
            <table className="table">
              <thead>
                <tr>
                  <th>Date</th>
                  <th style={{ textAlign: 'right' }}>Amount</th>
                  <th style={{ textAlign: 'center' }}>Method</th>
                  <th>Note</th>
                </tr>
              </thead>
              <tbody>
                {loadingPayments ? (
                  <tr>
                    <td colSpan="4" style={{ textAlign: 'center', color: 'var(--text-muted)', padding: '2rem 1.5rem' }}>
                      Loading transactions...
                    </td>
                  </tr>
                ) : payments.length === 0 ? (
                  <tr>
                    <td colSpan="4" style={{ textAlign: 'center', color: 'var(--text-muted)', padding: '2.5rem 1.5rem' }}>
                      <CreditCard size={28} style={{ opacity: 0.35, display: 'block', margin: '0 auto 0.5rem' }} />
                      {(paymentsFromDate || paymentsToDate) ? 'No transactions in this date range.' : 'No transactions recorded yet.'}
                    </td>
                  </tr>
                ) : (
                  payments.map((p, idx) => (
                    <tr key={p.id || idx}>
                      <td style={{ fontWeight: 600 }}>{formatDate(p.paymentDate)}</td>
                      <td style={{ textAlign: 'right', fontWeight: 700, color: '#047857' }}>
                        ₹{Number(p.amountPaid || 0).toLocaleString()}
                      </td>
                      <td style={{ textAlign: 'center' }}>
                        <span className="badge badge-secondary" style={{ fontSize: '0.7rem' }}>
                          {p.paymentMethod || 'ONLINE'}
                        </span>
                      </td>
                      <td style={{ fontSize: '0.8125rem', color: 'var(--text-muted)' }}>{p.note || '—'}</td>
                    </tr>
                  ))
                )}
              </tbody>
            </table>
          </div>
        </div>
      )}

      {/* ========================================================================= */}
      {/* TAB 3: MARKS */}
      {/* ========================================================================= */}
      {activeTab === 'marks' && isEnabled('MARKS') && (
        <div className="card">
          <div className="card-header" style={{ flexWrap: 'wrap', gap: '0.5rem' }}>
            <div>
              <h3 className="card-title">Academic Examination Results</h3>
              <p style={{ fontSize: '0.75rem', color: 'var(--text-muted)', margin: 0 }}>
                Subject-wise examination marks and performance evaluation
              </p>
            </div>
            <div style={{ display: 'flex', alignItems: 'center', gap: '0.5rem', flexWrap: 'wrap' }}>
              <select
                className="form-select"
                value={marksFilterExam}
                onChange={(e) => setMarksFilterExam(e.target.value)}
                style={{ height: '34px', fontSize: '0.8rem', padding: '0 0.5rem', minWidth: '140px' }}
              >
                <option value="">All Exams</option>
                {examOptions.map((e) => <option key={e} value={e}>{e}</option>)}
              </select>
              <select
                className="form-select"
                value={marksFilterSubject}
                onChange={(e) => setMarksFilterSubject(e.target.value)}
                style={{ height: '34px', fontSize: '0.8rem', padding: '0 0.5rem', minWidth: '140px' }}
              >
                <option value="">All Subjects</option>
                {subjectOptions.map((s) => <option key={s} value={s}>{s}</option>)}
                {subjectOptions.length > 0 && <option value={TOTAL_SUBJECT}>Total</option>}
              </select>
              <span className="badge badge-primary">
                Avg: {avgScore !== '—' ? `${avgScore}%` : '—'}
              </span>
            </div>
          </div>

          {/* Performance chart — follows the same Exam/Subject filters as the table below */}
          <div style={{ padding: '1.1rem 1.25rem 0.25rem' }}>
            {chartData.length === 0 ? (
              <div style={{ textAlign: 'center', color: 'var(--text-muted)', padding: '2rem 1rem', background: 'var(--bg-main)', borderRadius: 'var(--radius-sm)' }}>
                No graded marks to chart for this selection.
              </div>
            ) : (
              <ResponsiveContainer width="100%" height={280}>
                <ComposedChart data={chartData} margin={{ top: 10, right: 20, left: -10, bottom: 8 }}>
                  <defs>
                    <linearGradient id="marksBarGradient" x1="0" y1="0" x2="0" y2="1">
                      <stop offset="0%" stopColor="var(--primary)" stopOpacity={0.95} />
                      <stop offset="100%" stopColor="var(--primary)" stopOpacity={0.55} />
                    </linearGradient>
                  </defs>
                  <CartesianGrid strokeDasharray="3 3" stroke="var(--border-subtle)" vertical={false} />
                  <XAxis
                    dataKey="label"
                    tick={{ fontSize: 11, fill: 'var(--text-muted)' }}
                    interval={0}
                    angle={chartData.length > 5 ? -20 : 0}
                    textAnchor={chartData.length > 5 ? 'end' : 'middle'}
                    height={chartData.length > 5 ? 50 : 30}
                  />
                  <YAxis domain={[0, 100]} tick={{ fontSize: 11, fill: 'var(--text-muted)' }} unit="%" width={42} />
                  <Tooltip content={<MarksChartTooltip />} cursor={{ fill: 'var(--bg-main)' }} />
                  <ReferenceLine
                    y={chartAvgPct}
                    stroke="var(--text-muted)"
                    strokeDasharray="4 4"
                    label={{ value: `Avg ${chartAvgPct}%`, position: 'insideTopRight', fontSize: 11, fill: 'var(--text-muted)' }}
                  />
                  <Bar dataKey="pct" radius={[6, 6, 0, 0]} maxBarSize={48} animationDuration={700} fill="url(#marksBarGradient)">
                    {chartData.map((d, i) => (
                      <Cell key={i} fill={barColor(d.pct)} />
                    ))}
                  </Bar>
                  <Line
                    type="monotone"
                    dataKey="pct"
                    stroke="var(--primary)"
                    strokeWidth={2}
                    dot={{ r: 3, fill: 'var(--primary)' }}
                    animationDuration={700}
                  />
                </ComposedChart>
              </ResponsiveContainer>
            )}
          </div>

          <div className="table-container" style={{ border: 'none', borderRadius: 0 }}>
            <table className="table">
              <thead>
                <tr>
                  <th>Examination</th>
                  <th>Subject</th>
                  <th>Marks Obtained</th>
                  <th>Maximum Marks</th>
                  <th>Percentage</th>
                  <th>Grade</th>
                  <th>Teacher Remarks</th>
                </tr>
              </thead>
              <tbody>
                {marks.length === 0 ? (
                  <tr>
                    <td colSpan="7" style={{ textAlign: 'center', color: 'var(--text-muted)', padding: '3rem 1.5rem' }}>
                      <Award size={32} style={{ opacity: 0.35, display: 'block', margin: '0 auto 0.5rem' }} />
                      No examination marks published yet.
                    </td>
                  </tr>
                ) : filteredMarks.length === 0 ? (
                  <tr>
                    <td colSpan="7" style={{ textAlign: 'center', color: 'var(--text-muted)', padding: '2rem 1.5rem' }}>
                      No marks match the selected filters.
                    </td>
                  </tr>
                ) : (
                  filteredMarks.map((m, idx) => {
                    const pct = m.marksObtained !== null && m.maxMarks
                      ? `${Math.round((Number(m.marksObtained) / Number(m.maxMarks)) * 100)}%`
                      : '—';
                    return (
                      <tr key={m.id || idx}>
                        <td style={{ fontWeight: 600 }}>{m.examName}</td>
                        <td>
                          {m.subjectName}
                          {m.isTotal && (
                            <div style={{ fontSize: '0.72rem', color: 'var(--text-muted)' }}>
                              {m.subjectCount} subject{m.subjectCount === 1 ? '' : 's'}
                            </div>
                          )}
                        </td>
                        <td style={{ fontWeight: 700, fontSize: '0.925rem' }}>
                          {m.marksObtained !== null ? m.marksObtained : '—'}
                        </td>
                        <td>{m.maxMarks || 100}</td>
                        <td style={{ fontWeight: 600 }}>{pct}</td>
                        <td>
                          <span className={`badge ${['A+', 'A'].includes(m.grade) ? 'badge-success' : ['B+', 'B'].includes(m.grade) ? 'badge-primary' : m.grade === 'F' ? 'badge-danger' : 'badge-warning'}`}>
                            {m.grade || '—'}
                          </span>
                        </td>
                        <td style={{ color: 'var(--text-muted)', fontSize: '0.8125rem' }}>{m.isTotal
                          ? (m.absentCount > 0 ? `Absent in ${m.absentCount} subject${m.absentCount === 1 ? '' : 's'}` : '—')
                          : (m.remarks || '—')}</td>
                      </tr>
                    );
                  })
                )}
              </tbody>
            </table>
          </div>
        </div>
      )}

      {/* Board Results — high scorers entered by Super Admin */}
      {activeTab === 'board_results' && isEnabled('BOARD_RESULTS') && (
        <BoardResultsView results={boardResults} ownSchoolId={user?.schoolId} />
      )}

      {/* ========================================================================= */}
      {/* TAB 4: LEAVE */}
      {/* ========================================================================= */}
      {/* ========================================================================= */}
      {/* TAB: DAILY SCHEDULE */}
      {/* ========================================================================= */}
      {activeTab === 'schedule' && isEnabled('SCHEDULE') && (
        <div className="card">
          <div className="card-header" style={{ flexWrap: 'wrap', gap: '0.5rem' }}>
            <div>
              <h3 className="card-title">Daily Schedule</h3>
              <p style={{ fontSize: '0.75rem', color: 'var(--text-muted)', margin: 0 }}>
                {child.className}{child.section ? ` (${child.section})` : ''} — class timetable by block and session
              </p>
            </div>
            <div style={{ display: 'flex', alignItems: 'center', gap: '0.5rem' }}>
              <input
                type="date"
                className="form-input"
                value={scheduleDate}
                onChange={(e) => setScheduleDate(e.target.value)}
                title="Filter by date"
                style={{ height: '34px', fontSize: '0.8rem', padding: '0 0.5rem' }}
              />
              {scheduleDate && (
                <button
                  type="button"
                  className="btn btn-secondary btn-sm"
                  onClick={() => setScheduleDate('')}
                >
                  Clear
                </button>
              )}
              <button
                type="button"
                className="btn btn-secondary btn-sm"
                onClick={loadSchedule}
                disabled={scheduleLoading}
                title="Refresh"
              >
                <RotateCcw size={13} className={scheduleLoading ? 'animate-spin' : ''} />
              </button>
            </div>
          </div>
          <div className="table-container" style={{ border: 'none', borderRadius: 0 }}>
            <table className="table">
              <thead>
                <tr>
                  <th>Date</th>
                  <th>Subject</th>
                  <th>Staff</th>
                  <th>Session</th>
                  <th>Block</th>
                </tr>
              </thead>
              <tbody>
                {scheduleLoading ? (
                  <tr><td colSpan={5} style={{ textAlign: 'center', color: 'var(--text-muted)', padding: '2rem' }}>Loading...</td></tr>
                ) : schedule.length === 0 ? (
                  <tr>
                    <td colSpan={5} style={{ textAlign: 'center', color: 'var(--text-muted)', padding: '3rem 1.5rem' }}>
                      <CalendarDays size={32} style={{ opacity: 0.35, display: 'block', margin: '0 auto 0.5rem' }} />
                      {scheduleDate ? 'No schedule for this date.' : 'No schedule entries yet.'}
                    </td>
                  </tr>
                ) : (
                  schedule.map((e) => (
                    <tr key={e.id}>
                      <td style={{ fontWeight: 600 }}>{e.scheduleDate}</td>
                      <td>{e.subjectName}</td>
                      <td>{e.teacherName || '—'}</td>
                      <td>{e.sessionName || '—'}</td>
                      <td>{e.block} Block</td>
                    </tr>
                  ))
                )}
              </tbody>
            </table>
          </div>
          <ScheduleUpdates
            load={() => notificationService.getScheduleUpdates({ className: child?.className })}
            reloadKey={`${activeTab}-${child?.id}`}
          />
        </div>
      )}

      {activeTab === 'leave' && isEnabled('LEAVE') && (
        <div style={{ display: 'flex', flexDirection: 'column', gap: '1.25rem' }}>
          {/* Leave Notifications from school */}
          {leaveNotifs.length > 0 && (
            <div className="card">
              <div className="card-header">
                <h3 className="card-title" style={{ display: 'flex', alignItems: 'center', gap: '0.45rem', fontSize: '0.95rem' }}>
                  <Bell size={15} color="var(--warning)" />
                  Leave Alerts
                </h3>
                <span className="badge badge-warning">{leaveNotifs.length}</span>
              </div>
              <div style={{ padding: '0.75rem 1.25rem', display: 'flex', flexDirection: 'column', gap: '0.6rem' }}>
                {leaveNotifs.map((n) => (
                  <div
                    key={n.id}
                    style={{
                      padding: '0.75rem 1rem',
                      background: 'var(--bg-main)',
                      border: '1px solid var(--border-subtle)',
                      borderLeft: '3px solid var(--warning)',
                      borderRadius: 'var(--radius-sm)',
                      display: 'flex',
                      justifyContent: 'space-between',
                      alignItems: 'flex-start',
                      gap: '0.75rem',
                    }}
                  >
                    <div style={{ fontSize: '0.875rem', color: 'var(--text-main)', lineHeight: 1.5 }}>{n.message}</div>
                    <span style={{ fontSize: '0.725rem', color: 'var(--text-muted)', whiteSpace: 'nowrap', display: 'flex', alignItems: 'center', gap: '0.3rem', flexShrink: 0 }}>
                      <Calendar size={11} /> {formatDate(n.date)}
                    </span>
                  </div>
                ))}
              </div>
            </div>
          )}

          {/* Submit Leave Request Card */}
          <div className="card">
            <div className="card-header">
              <h3 className="card-title" style={{ display: 'flex', alignItems: 'center', gap: '0.45rem' }}>
                <Send size={15} color="var(--primary)" />
                Submit Leave Notice
              </h3>
            </div>
            <div className="card-body">
              <form onSubmit={handleSubmitLeave}>
                <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(220px, 1fr))', gap: '1rem', marginBottom: '1rem' }}>
                  <div className="form-group" style={{ margin: 0 }}>
                    <label className="form-label">
                      Leave Date *
                    </label>
                    <input
                      type="date"
                      className="form-input"
                      value={leaveForm.startDate}
                      min={new Date().toISOString().split('T')[0]}
                      onChange={(e) => setLeaveForm({ ...leaveForm, startDate: e.target.value })}
                      required
                    />
                  </div>

                  <div className="form-group" style={{ margin: 0 }}>
                    <label className="form-label" htmlFor="leave-session">
                      Session *
                    </label>
                    <select
                      id="leave-session"
                      className="form-select"
                      value={leaveForm.session}
                      onChange={(e) => setLeaveForm({ ...leaveForm, session: e.target.value })}
                      required
                    >
                      <option value="">Select...</option>
                      {SESSION_OPTIONS.map((s) => (
                        <option key={s} value={s}>{s}</option>
                      ))}
                    </select>
                  </div>

                  <div className="form-group" style={{ margin: 0 }}>
                    <label className="form-label">
                      Reason *
                    </label>
                    <select
                      className="form-select"
                      value={leaveForm.selectedReasonId}
                      onChange={(e) => setLeaveForm({ ...leaveForm, selectedReasonId: e.target.value })}
                      required
                    >
                      <option value="">Select Reason</option>
                      {leaveReasons.map((r) => (
                        <option key={r.id} value={r.id}>
                          {r.englishReason} / {r.tamilMeaning}
                        </option>
                      ))}
                      <option value="OTHER">Other / மற்றவை</option>
                    </select>
                  </div>
                </div>

                {leaveForm.selectedReasonId === 'OTHER' && (
                  <div className="form-group" style={{ marginBottom: '1rem' }}>
                    <label className="form-label">
                      Enter your reason *
                    </label>
                    <textarea
                      className="form-textarea"
                      rows={2}
                      placeholder="Enter your reason"
                      value={leaveForm.customReason}
                      onChange={(e) => setLeaveForm({ ...leaveForm, customReason: e.target.value })}
                      required
                    />
                  </div>
                )}

                <div style={{ display: 'flex', justifyContent: 'flex-end' }}>
                  <button
                    type="submit"
                    className="btn btn-primary"
                    disabled={submittingLeave}
                  >
                    <Send size={14} />
                    <span>{submittingLeave ? 'Submitting Leave...' : 'Submit Leave Request'}</span>
                  </button>
                </div>
              </form>
            </div>
          </div>

          {/* Submitted Leave History Table */}
          <div className="card">
            <div className="card-header">
              <h3 className="card-title">MY LEAVE RECORDS</h3>
              <span className="badge badge-secondary">{leaveRequests.length} Records</span>
            </div>
            <div className="table-container" style={{ border: 'none', borderRadius: 0 }}>
              <table className="table">
                <thead>
                  <tr>
                    <th>Record #</th>
                    <th>Leave Date</th>
                    <th>Session</th>
                    <th>Reason</th>
                    <th>Submitted On</th>
                    <th>Recorded By</th>
                    <th style={{ textAlign: 'center' }}>Status</th>
                  </tr>
                </thead>
                <tbody>
                  {leaveRequests.length === 0 ? (
                    <tr>
                      <td colSpan="7" style={{ textAlign: 'center', color: 'var(--text-muted)', padding: '2.5rem' }}>
                        No leave records submitted yet.
                      </td>
                    </tr>
                  ) : (
                    leaveRequests.map((req) => (
                      <tr key={req.id}>
                        <td><strong>#{req.id}</strong></td>
                        <td style={{ fontWeight: 600 }}>{req.startDate}</td>
                        <td>{req.session || '—'}</td>
                        <td style={{ maxWidth: '360px' }}>{req.reason || '—'}</td>
                        <td style={{ fontSize: '0.8125rem', color: 'var(--text-muted)' }}>
                          {formatDate(req.createdAt)}
                        </td>
                        <td>
                          {(() => {
                            const by = (req.recordedBy || 'PARENT').toUpperCase();
                            const who = by === 'ADMIN' ? 'School Admin' : by === 'TEACHER' ? 'Teacher' : 'You (Parent)';
                            const name = req.recordedByName && by !== 'PARENT' ? ` – ${req.recordedByName}` : '';
                            return (
                              <span className={`badge ${by === 'PARENT' ? 'badge-secondary' : 'badge-warning'}`}>
                                {who}{name}
                              </span>
                            );
                          })()}
                        </td>
                        <td style={{ textAlign: 'center' }}>
                          <span className="badge badge-primary">
                            RECORDED
                          </span>
                        </td>
                      </tr>
                    ))
                  )}
                </tbody>
              </table>
            </div>
          </div>
        </div>
      )}

      {/* ========================================================================= */}
      {/* TAB 5: NOTIFICATIONS */}
      {/* ========================================================================= */}
      {activeTab === 'notifications' && isEnabled('NOTIFICATIONS') && (
        <div className="card">
          <div className="card-header">
            <div>
              <h3 className="card-title">School Announcements & Notices</h3>
              <p style={{ fontSize: '0.75rem', color: 'var(--text-muted)', margin: 0 }}>
                Official broadcasts and communications from school administration
              </p>
            </div>
            <span className="badge badge-secondary">{schoolAlerts.length} Announcements</span>
          </div>
          <div style={{ padding: '1rem 1.25rem' }}>
            {schoolAlerts.length === 0 ? (
              <div style={{ textAlign: 'center', color: 'var(--text-muted)', padding: '3rem 1.5rem' }}>
                <Bell size={32} style={{ opacity: 0.35, display: 'block', margin: '0 auto 0.5rem' }} />
                No announcements published yet.
              </div>
            ) : (
              <div style={{ display: 'flex', flexDirection: 'column', gap: '0.75rem' }}>
                {schoolAlerts.map((n) => (
                  <div
                    key={n.id}
                    style={{
                      padding: '1rem',
                      background: 'var(--bg-main)',
                      border: '1px solid var(--border-subtle)',
                      borderRadius: 'var(--radius-sm)',
                    }}
                  >
                    <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '0.4rem' }}>
                      <span className="badge badge-primary">School Notice</span>
                      <span style={{ fontSize: '0.75rem', color: 'var(--text-muted)', display: 'flex', alignItems: 'center', gap: '0.35rem' }}>
                        <Calendar size={11} /> {formatDate(n.date)}
                      </span>
                    </div>
                    <div style={{ fontSize: '0.875rem', color: 'var(--text-main)', lineHeight: 1.5, whiteSpace: 'pre-line' }}>
                      {n.message}
                    </div>
                  </div>
                ))}
              </div>
            )}
          </div>
        </div>
      )}
    </div>
  );
};
