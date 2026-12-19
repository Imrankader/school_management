import React, { useState, useEffect, useRef } from 'react';
import { managementAccountService } from '../../services/managementAccountService';
import { schoolService } from '../../services/schoolService';
import { useToast } from '../../context/ToastContext';
import { Modal } from '../../components/common/Modal';
import { Breadcrumb } from '../../components/common/Breadcrumb';
import {
  Briefcase,
  Mail,
  UserPlus,
  Pencil,
  PauseCircle,
  PlayCircle,
  Ban,
  KeyRound,
  ShieldCheck,
} from 'lucide-react';

// Matches the backend's designation resolution exactly ("Other".equals(designation) ?
// customDesignation : designation, from Task 5) — picking "Other" sends designation="Other"
// plus the free-text customDesignation; any other pick sends that value with customDesignation=null.
const DESIGNATION_OPTIONS = ['Correspondent', 'Chairman', 'Owner', 'Principal', 'Headmaster', 'Other'];

const EMPTY_ADD_FORM = { name: '', email: '', password: '', designation: 'Correspondent', customDesignation: '' };

// An account's stored designation is already resolved server-side (e.g. a custom title is
// stored as-is, not as "Other") — so pre-filling the edit form must reverse that: if the
// stored value isn't one of the fixed options, show "Other" with the stored text as the
// custom value, exactly mirroring how `create`/`update` resolve it going the other way.
const designationToForm = (designation) => {
  if (DESIGNATION_OPTIONS.includes(designation)) {
    return { designation, customDesignation: '' };
  }
  return { designation: 'Other', customDesignation: designation || '' };
};

const resolveDesignationPayload = (form) => ({
  designation: form.designation,
  customDesignation: form.designation === 'Other' ? form.customDesignation.trim() : null,
});

// The 17 permission keys (Task 3/8), grouped and labeled in plain language for this panel.
// Key strings here must match ManagementPermission.java's constants exactly — the backend
// matches on these literals.
const MODULE_PERMISSIONS = [
  { key: 'MGMT_OVERVIEW', label: 'Overview' },
  { key: 'MGMT_STUDENTS', label: 'Students' },
  { key: 'MGMT_STAFF', label: 'Staff' },
  { key: 'MGMT_ATTENDANCE', label: 'Attendance' },
  { key: 'MGMT_SCHEDULE', label: 'Daily Schedule' },
  { key: 'MGMT_FINANCE', label: 'Finance' },
  { key: 'MGMT_EXAMINATIONS', label: 'Examinations' },
  { key: 'MGMT_BOARD_RESULTS', label: 'Board Results' },
  { key: 'MGMT_NOTIFICATIONS', label: 'Notifications' },
  { key: 'MGMT_SUBSCRIPTION', label: 'Subscription' },
];

const REPORT_PERMISSIONS = [
  { key: 'REPORT_STUDENTS', label: 'Student reports' },
  { key: 'REPORT_STAFF', label: 'Staff reports' },
  { key: 'REPORT_ATTENDANCE', label: 'Attendance reports' },
  { key: 'REPORT_FINANCE', label: 'Finance reports' },
  { key: 'REPORT_EXAMINATIONS', label: 'Examination reports' },
  { key: 'REPORT_BOARD_RESULTS', label: 'Board Results reports' },
];

const SENSITIVE_PERMISSIONS = [
  { key: 'SENSITIVE_DATA', label: 'Show unmasked contact info and individual fee figures' },
];

const PERMISSION_GROUPS = [
  { title: 'Module view', subtitle: 'Which portal sections can they see', items: MODULE_PERMISSIONS },
  { title: 'Report download', subtitle: 'Which reports can they download', items: REPORT_PERMISSIONS },
  { title: 'Sensitive data', subtitle: null, items: SENSITIVE_PERMISSIONS },
];

// Flat list of all 17 keys — used to build the full submit payload (checked AND unchecked),
// since the backend only upserts keys present in the array and never clears an absent one.
const ALL_PERMISSION_KEYS = [...MODULE_PERMISSIONS, ...REPORT_PERMISSIONS, ...SENSITIVE_PERMISSIONS].map(
  (p) => p.key
);

export const ManagementAccountsPage = () => {
  const [schools, setSchools] = useState([]);
  const [selectedSchoolId, setSelectedSchoolId] = useState('');
  const [accounts, setAccounts] = useState([]);
  const [loading, setLoading] = useState(false);

  const [addModalOpen, setAddModalOpen] = useState(false);
  const [addForm, setAddForm] = useState(EMPTY_ADD_FORM);
  const [addingAccount, setAddingAccount] = useState(false);

  const [editAccount, setEditAccount] = useState(null);
  const [editForm, setEditForm] = useState(EMPTY_ADD_FORM);
  const [savingEdit, setSavingEdit] = useState(false);

  const [resetModalAccount, setResetModalAccount] = useState(null);
  const [resetPasswordValue, setResetPasswordValue] = useState('');
  const [resetting, setResetting] = useState(false);

  const [permissionsAccount, setPermissionsAccount] = useState(null);
  const [permissionsForm, setPermissionsForm] = useState({});
  const [loadingPermissions, setLoadingPermissions] = useState(false);
  const [savingPermissions, setSavingPermissions] = useState(false);
  // Tracks which account's permissions fetch is the most recently requested one, so a slow
  // response for an account the panel has since moved on from can't overwrite the form with
  // stale cross-account data (see handleOpenPermissions).
  const permissionsRequestIdRef = useRef(null);

  const { addToast } = useToast();

  useEffect(() => {
    loadSchools();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  useEffect(() => {
    if (selectedSchoolId) loadAccounts(selectedSchoolId);
    else setAccounts([]);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [selectedSchoolId]);

  const loadSchools = async () => {
    try {
      const res = await schoolService.listSchools();
      if (res.success && res.data) setSchools(res.data);
    } catch {
      addToast('Failed to load schools', 'error');
    }
  };

  const loadAccounts = async (schoolId) => {
    try {
      setLoading(true);
      const res = await managementAccountService.list(schoolId);
      setAccounts(res.success && res.data ? res.data : []);
    } catch {
      addToast('Failed to load management accounts', 'error');
    } finally {
      setLoading(false);
    }
  };

  const handleOpenAdd = () => {
    setAddForm(EMPTY_ADD_FORM);
    setAddModalOpen(true);
  };

  const handleAddAccount = async (e) => {
    e.preventDefault();
    if (!selectedSchoolId) {
      addToast('Select a school first.', 'warning');
      return;
    }
    if (!addForm.name.trim() || !addForm.email.trim()) {
      addToast('Name and email are required.', 'warning');
      return;
    }
    if (!addForm.password || addForm.password.trim().length < 4) {
      addToast('Password must be at least 4 characters.', 'warning');
      return;
    }
    if (addForm.designation === 'Other' && !addForm.customDesignation.trim()) {
      addToast('Enter a designation for "Other".', 'warning');
      return;
    }
    setAddingAccount(true);
    try {
      await managementAccountService.create({
        name: addForm.name.trim(),
        email: addForm.email.trim(),
        password: addForm.password.trim(),
        schoolId: Number(selectedSchoolId),
        ...resolveDesignationPayload(addForm),
      });
      addToast(`Management account created for ${addForm.name.trim()}.`, 'success');
      setAddModalOpen(false);
      loadAccounts(selectedSchoolId);
    } catch (err) {
      addToast(err.response?.data?.message || 'Failed to create management account', 'error');
    } finally {
      setAddingAccount(false);
    }
  };

  const handleOpenEdit = (account) => {
    setEditAccount(account);
    setEditForm({
      name: account.name || '',
      email: account.email || '',
      password: '',
      ...designationToForm(account.designation),
    });
  };

  const handleSaveEdit = async (e) => {
    e.preventDefault();
    if (!editAccount) return;
    if (!editForm.name.trim() || !editForm.email.trim()) {
      addToast('Name and email are required.', 'warning');
      return;
    }
    if (editForm.designation === 'Other' && !editForm.customDesignation.trim()) {
      addToast('Enter a designation for "Other".', 'warning');
      return;
    }
    setSavingEdit(true);
    try {
      await managementAccountService.update(editAccount.id, {
        name: editForm.name.trim(),
        email: editForm.email.trim(),
        ...resolveDesignationPayload(editForm),
      });
      addToast(`Management account updated for ${editForm.name.trim()}.`, 'success');
      setEditAccount(null);
      loadAccounts(selectedSchoolId);
    } catch (err) {
      addToast(err.response?.data?.message || 'Failed to update management account', 'error');
    } finally {
      setSavingEdit(false);
    }
  };

  const handleSetStatus = async (account, status) => {
    try {
      await managementAccountService.setStatus(account.id, status);
      addToast(`${account.name} is now ${status.toLowerCase()}.`, 'success');
      loadAccounts(selectedSchoolId);
    } catch (err) {
      addToast(err.response?.data?.message || 'Failed to update status', 'error');
    }
  };

  const handleResetPassword = async () => {
    if (!resetModalAccount) return;
    if (!resetPasswordValue || resetPasswordValue.trim().length < 4) {
      addToast('Password must be at least 4 characters.', 'warning');
      return;
    }
    setResetting(true);
    try {
      await managementAccountService.resetPassword(resetModalAccount.id, resetPasswordValue.trim());
      addToast(`Password updated for ${resetModalAccount.name}.`, 'success');
      setResetModalAccount(null);
      setResetPasswordValue('');
    } catch (err) {
      addToast(err.response?.data?.message || 'Failed to update password', 'error');
    } finally {
      setResetting(false);
    }
  };

  const handleOpenPermissions = async (account) => {
    // Captured so this request can recognize later, when its promise settles, whether the
    // panel has since moved on to a different account (closed-then-reopened-for-B) — in which
    // case its result is stale and must be discarded rather than applied over B's state.
    const requestId = account.id;
    permissionsRequestIdRef.current = requestId;
    setPermissionsAccount(account);
    setPermissionsForm({});
    setLoadingPermissions(true);
    try {
      const res = await managementAccountService.getPermissions(account.id);
      if (permissionsRequestIdRef.current !== requestId) return; // superseded by a newer open
      const granted = res.success && res.data ? res.data : [];
      const nextForm = {};
      ALL_PERMISSION_KEYS.forEach((key) => {
        const match = granted.find((p) => p.permissionKey === key);
        nextForm[key] = !!match?.allowed;
      });
      setPermissionsForm(nextForm);
    } catch (err) {
      if (permissionsRequestIdRef.current !== requestId) return; // superseded by a newer open
      addToast(err.response?.data?.message || 'Failed to load permissions', 'error');
      setPermissionsAccount(null);
    } finally {
      if (permissionsRequestIdRef.current === requestId) {
        setLoadingPermissions(false);
      }
    }
  };

  const handleTogglePermission = (key) => {
    setPermissionsForm((prev) => ({ ...prev, [key]: !prev[key] }));
  };

  const handleSavePermissions = async () => {
    if (!permissionsAccount) return;
    setSavingPermissions(true);
    try {
      // Always submit all 17 keys (checked AND unchecked) — the backend only upserts keys
      // present in the array and does not clear keys that are absent.
      const payload = ALL_PERMISSION_KEYS.map((key) => ({
        permissionKey: key,
        allowed: !!permissionsForm[key],
      }));
      await managementAccountService.setPermissions(permissionsAccount.id, payload);
      addToast(`Permissions updated for ${permissionsAccount.name}.`, 'success');
      setPermissionsAccount(null);
    } catch (err) {
      addToast(err.response?.data?.message || 'Failed to update permissions', 'error');
    } finally {
      setSavingPermissions(false);
    }
  };

  const statusBadgeClass = (status) => {
    if (status === 'ACTIVE') return 'badge-success';
    if (status === 'SUSPENDED') return 'badge-warning';
    if (status === 'REVOKED') return 'badge-danger';
    return 'badge-secondary';
  };

  return (
    <div>
      <Breadcrumb items={[{ label: 'Management Accounts' }]} />
      <div className="page-header" style={{ marginBottom: '1.25rem' }}>
        <div>
          <h1 className="page-title">Management Accounts</h1>
          <p className="page-subtitle">
            School Owners, Correspondents and other management logins for a school.
          </p>
        </div>
        <div style={{ display: 'flex', alignItems: 'center', gap: '0.75rem' }}>
          <span className="badge badge-secondary">{accounts.length} Accounts</span>
          <button type="button" className="btn btn-primary" onClick={handleOpenAdd} disabled={!selectedSchoolId}>
            <UserPlus size={16} /> Add Management Account
          </button>
        </div>
      </div>

      <div className="card" style={{ marginBottom: '1.25rem', padding: '0.75rem 1rem' }}>
        <div className="form-group" style={{ marginBottom: 0, maxWidth: '360px' }}>
          <label className="form-label">School</label>
          <select
            className="form-select"
            value={selectedSchoolId}
            onChange={(e) => setSelectedSchoolId(e.target.value)}
          >
            <option value="">-- Select a school --</option>
            {schools.map((s) => (
              <option key={s.id} value={s.id}>{s.name}</option>
            ))}
          </select>
        </div>
      </div>

      <div className="table-container">
        <table className="table">
          <thead>
            <tr>
              <th>Name</th>
              <th>Email</th>
              <th>Designation</th>
              <th>Status</th>
              <th>Created</th>
              <th style={{ textAlign: 'right' }}>Actions</th>
            </tr>
          </thead>
          <tbody>
            {!selectedSchoolId ? (
              <tr>
                <td colSpan="6" style={{ textAlign: 'center', color: 'var(--text-muted)', padding: '2.5rem' }}>
                  Select a school above to view its management accounts.
                </td>
              </tr>
            ) : accounts.length === 0 ? (
              <tr>
                <td colSpan="6" style={{ textAlign: 'center', color: 'var(--text-muted)', padding: '2.5rem' }}>
                  {loading ? 'Loading management accounts...' : 'No management accounts found for this school.'}
                </td>
              </tr>
            ) : (
              accounts.map((a) => (
                <tr key={a.id}>
                  <td style={{ fontWeight: 600 }}>{a.name}</td>
                  <td>
                    <div style={{ display: 'flex', alignItems: 'center', gap: '0.4rem', color: 'var(--text-muted)' }}>
                      <Mail size={14} /> {a.email}
                    </div>
                  </td>
                  <td>
                    <span className="badge badge-primary" style={{ display: 'inline-flex', alignItems: 'center', gap: '0.3rem' }}>
                      <Briefcase size={11} /> {a.designation || '—'}
                    </span>
                  </td>
                  <td>
                    <span className={`badge ${statusBadgeClass(a.status)}`}>{a.status}</span>
                  </td>
                  <td>
                    {a.createdAt ? new Date(a.createdAt).toLocaleDateString() : '—'}
                  </td>
                  <td style={{ textAlign: 'right' }}>
                    <div style={{ display: 'flex', justifyContent: 'flex-end', gap: '0.5rem', flexWrap: 'wrap' }}>
                      <button type="button" className="btn btn-secondary btn-sm" onClick={() => handleOpenEdit(a)}>
                        <Pencil size={13} /> Edit
                      </button>
                      <button
                        type="button"
                        className="btn btn-secondary btn-sm"
                        onClick={() => { setResetModalAccount(a); setResetPasswordValue(''); }}
                      >
                        <KeyRound size={13} /> Reset Password
                      </button>
                      <button type="button" className="btn btn-secondary btn-sm" onClick={() => handleOpenPermissions(a)}>
                        <ShieldCheck size={13} /> Permissions
                      </button>
                      {a.status === 'SUSPENDED' && (
                        <button type="button" className="btn btn-secondary btn-sm" onClick={() => handleSetStatus(a, 'ACTIVE')}>
                          <PlayCircle size={13} /> Reactivate
                        </button>
                      )}
                      {a.status === 'ACTIVE' && (
                        <button type="button" className="btn btn-secondary btn-sm" onClick={() => handleSetStatus(a, 'SUSPENDED')}>
                          <PauseCircle size={13} /> Suspend
                        </button>
                      )}
                      {a.status !== 'REVOKED' && (
                        <button
                          type="button"
                          className="btn btn-secondary btn-sm"
                          style={{ color: '#ef4444' }}
                          onClick={() => {
                            if (window.confirm(`Revoke ${a.name}'s account? This is permanent and cannot be undone.`)) {
                              handleSetStatus(a, 'REVOKED');
                            }
                          }}
                        >
                          <Ban size={13} /> Revoke
                        </button>
                      )}
                    </div>
                  </td>
                </tr>
              ))
            )}
          </tbody>
        </table>
      </div>

      <Modal
        isOpen={addModalOpen}
        onClose={() => setAddModalOpen(false)}
        title="Add Management Account"
        icon={UserPlus}
        footer={
          <>
            <button type="button" className="btn btn-secondary" onClick={() => setAddModalOpen(false)}>Cancel</button>
            <button type="submit" form="addManagementAccountForm" className="btn btn-primary" disabled={addingAccount}>
              {addingAccount ? 'Creating...' : 'Create Account'}
            </button>
          </>
        }
      >
        <form id="addManagementAccountForm" onSubmit={handleAddAccount}>
          <div className="form-group">
            <label className="form-label">Full Name</label>
            <input
              type="text"
              className="form-input"
              required
              placeholder="e.g. Fathima Begum"
              value={addForm.name}
              onChange={(e) => setAddForm({ ...addForm, name: e.target.value })}
            />
          </div>

          <div className="form-group">
            <label className="form-label">Email Address</label>
            <input
              type="email"
              className="form-input"
              required
              placeholder="e.g. owner@school.com"
              value={addForm.email}
              onChange={(e) => setAddForm({ ...addForm, email: e.target.value })}
            />
          </div>

          <div className="form-group">
            <label className="form-label">Password</label>
            <input
              type="text"
              className="form-input"
              required
              placeholder="At least 4 characters"
              value={addForm.password}
              onChange={(e) => setAddForm({ ...addForm, password: e.target.value })}
            />
          </div>

          <div className="form-group">
            <label className="form-label">Designation</label>
            <select
              className="form-select"
              value={addForm.designation}
              onChange={(e) => setAddForm({ ...addForm, designation: e.target.value })}
            >
              {DESIGNATION_OPTIONS.map((d) => (
                <option key={d} value={d}>{d}</option>
              ))}
            </select>
          </div>

          {addForm.designation === 'Other' && (
            <div className="form-group" style={{ marginBottom: 0 }}>
              <label className="form-label">Custom Designation</label>
              <input
                type="text"
                className="form-input"
                required
                placeholder="e.g. Trustee"
                value={addForm.customDesignation}
                onChange={(e) => setAddForm({ ...addForm, customDesignation: e.target.value })}
              />
            </div>
          )}
        </form>
      </Modal>

      <Modal
        isOpen={!!editAccount}
        onClose={() => setEditAccount(null)}
        title={`Edit Management Account — ${editAccount?.name || ''}`}
        icon={Pencil}
        footer={
          <>
            <button type="button" className="btn btn-secondary" onClick={() => setEditAccount(null)}>Cancel</button>
            <button type="submit" form="editManagementAccountForm" className="btn btn-primary" disabled={savingEdit}>
              {savingEdit ? 'Saving...' : 'Save'}
            </button>
          </>
        }
      >
        <form id="editManagementAccountForm" onSubmit={handleSaveEdit}>
          <div className="form-group">
            <label className="form-label">Full Name</label>
            <input
              type="text"
              className="form-input"
              required
              value={editForm.name}
              onChange={(e) => setEditForm({ ...editForm, name: e.target.value })}
            />
          </div>

          <div className="form-group">
            <label className="form-label">Email Address</label>
            <input
              type="email"
              className="form-input"
              required
              value={editForm.email}
              onChange={(e) => setEditForm({ ...editForm, email: e.target.value })}
            />
          </div>

          <div className="form-group">
            <label className="form-label">Designation</label>
            <select
              className="form-select"
              value={editForm.designation}
              onChange={(e) => setEditForm({ ...editForm, designation: e.target.value })}
            >
              {DESIGNATION_OPTIONS.map((d) => (
                <option key={d} value={d}>{d}</option>
              ))}
            </select>
          </div>

          {editForm.designation === 'Other' && (
            <div className="form-group" style={{ marginBottom: 0 }}>
              <label className="form-label">Custom Designation</label>
              <input
                type="text"
                className="form-input"
                required
                placeholder="e.g. Trustee"
                value={editForm.customDesignation}
                onChange={(e) => setEditForm({ ...editForm, customDesignation: e.target.value })}
              />
            </div>
          )}
        </form>
      </Modal>

      <Modal
        isOpen={!!resetModalAccount}
        onClose={() => setResetModalAccount(null)}
        title={`Reset Password — ${resetModalAccount?.name || ''}`}
        icon={KeyRound}
        footer={
          <>
            <button type="button" className="btn btn-secondary" onClick={() => setResetModalAccount(null)}>Cancel</button>
            <button type="button" className="btn btn-primary" onClick={handleResetPassword} disabled={resetting}>
              {resetting ? 'Saving...' : 'Save New Password'}
            </button>
          </>
        }
      >
        <div className="form-group" style={{ marginBottom: 0 }}>
          <label className="form-label">New Password</label>
          <input
            type="text"
            className="form-input"
            placeholder="At least 4 characters"
            value={resetPasswordValue}
            onChange={(e) => setResetPasswordValue(e.target.value)}
            autoFocus
          />
        </div>
      </Modal>

      <Modal
        isOpen={!!permissionsAccount}
        onClose={() => setPermissionsAccount(null)}
        title={`Permissions — ${permissionsAccount?.name || ''}`}
        icon={ShieldCheck}
        maxWidth="640px"
        footer={
          <>
            <button type="button" className="btn btn-secondary" onClick={() => setPermissionsAccount(null)}>Cancel</button>
            <button
              type="button"
              className="btn btn-primary"
              onClick={handleSavePermissions}
              disabled={loadingPermissions || savingPermissions}
            >
              {savingPermissions ? 'Saving...' : 'Save Permissions'}
            </button>
          </>
        }
      >
        {loadingPermissions ? (
          <p style={{ color: 'var(--text-muted)' }}>Loading permissions...</p>
        ) : (
          PERMISSION_GROUPS.map((group, idx) => (
            <div
              key={group.title}
              className="form-group"
              style={idx === PERMISSION_GROUPS.length - 1 ? { marginBottom: 0 } : undefined}
            >
              <label className="form-label">{group.title}</label>
              {group.subtitle && (
                <p style={{ margin: '0 0 0.5rem', fontSize: '0.8rem', color: 'var(--text-muted)' }}>
                  {group.subtitle}
                </p>
              )}
              <div style={{ display: 'flex', flexDirection: 'column', gap: '0.45rem' }}>
                {group.items.map((item) => (
                  <label
                    key={item.key}
                    style={{ display: 'flex', alignItems: 'center', gap: '0.5rem', fontWeight: 400, cursor: 'pointer' }}
                  >
                    <input
                      type="checkbox"
                      checked={!!permissionsForm[item.key]}
                      onChange={() => handleTogglePermission(item.key)}
                    />
                    {item.label}
                  </label>
                ))}
              </div>
            </div>
          ))
        )}
      </Modal>
    </div>
  );
};
