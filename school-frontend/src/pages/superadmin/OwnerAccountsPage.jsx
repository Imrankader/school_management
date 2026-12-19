import React, { useEffect, useState } from 'react';
import { ownerAccountService } from '../../services/ownerAccountService';
import { useToast } from '../../context/ToastContext';
import { Modal } from '../../components/common/Modal';
import { Mail, UserPlus, PauseCircle, PlayCircle, KeyRound } from 'lucide-react';

const EMPTY_FORM = { name: '', email: '', password: '' };
const MIN_PASSWORD = 8;

// Super Admin: the business owner's own logins. They see prices, costs and profit, and no student data.
export const OwnerAccountsPage = () => {
  const [accounts, setAccounts] = useState([]);
  const [loading, setLoading] = useState(true);

  const [addOpen, setAddOpen] = useState(false);
  const [form, setForm] = useState(EMPTY_FORM);
  const [saving, setSaving] = useState(false);

  const [resetAccount, setResetAccount] = useState(null);
  const [newPassword, setNewPassword] = useState('');
  const [resetting, setResetting] = useState(false);

  const { addToast } = useToast();

  const load = async () => {
    try {
      setLoading(true);
      const res = await ownerAccountService.list();
      setAccounts(res.success && res.data ? res.data : []);
    } catch (err) {
      addToast(err.response?.data?.message || 'Could not load the owner accounts.', 'error');
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    load();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  const handleAdd = async (e) => {
    e.preventDefault();
    if (!form.name.trim() || !form.email.trim()) {
      addToast('Enter a name and an email.', 'warning');
      return;
    }
    if (form.password.length < MIN_PASSWORD) {
      addToast(`The password must have at least ${MIN_PASSWORD} characters.`, 'warning');
      return;
    }
    setSaving(true);
    try {
      await ownerAccountService.create({ name: form.name.trim(), email: form.email.trim(), password: form.password });
      addToast(`Owner account created for ${form.name.trim()}.`, 'success');
      setAddOpen(false);
      setForm(EMPTY_FORM);
      load();
    } catch (err) {
      addToast(err.response?.data?.message || 'Could not create the owner account.', 'error');
    } finally {
      setSaving(false);
    }
  };

  const handleStatus = async (account, status) => {
    try {
      await ownerAccountService.setStatus(account.id, status);
      addToast(`${account.name} is now ${status === 'ACTIVE' ? 'active' : 'suspended'}.`, 'success');
      load();
    } catch (err) {
      addToast(err.response?.data?.message || 'Could not change the status.', 'error');
    }
  };

  const handleReset = async (e) => {
    e.preventDefault();
    if (!resetAccount) return;
    if (newPassword.length < MIN_PASSWORD) {
      addToast(`The password must have at least ${MIN_PASSWORD} characters.`, 'warning');
      return;
    }
    setResetting(true);
    try {
      await ownerAccountService.resetPassword(resetAccount.id, newPassword);
      addToast(`The password of ${resetAccount.name} was changed.`, 'success');
      setResetAccount(null);
      setNewPassword('');
    } catch (err) {
      addToast(err.response?.data?.message || 'Could not change the password.', 'error');
    } finally {
      setResetting(false);
    }
  };

  const statusClass = (status) => (status === 'ACTIVE' ? 'badge-success' : 'badge-warning');

  return (
    <div>
      <div className="page-header" style={{ marginBottom: '1.25rem' }}>
        <div>
          <h1 className="page-title">Owner Accounts</h1>
          <p className="page-subtitle">Owner accounts see prices, costs and profit. They cannot see student data.</p>
        </div>
        <div style={{ display: 'flex', alignItems: 'center', gap: '0.75rem' }}>
          <span className="badge badge-secondary">{accounts.length} {accounts.length === 1 ? 'Account' : 'Accounts'}</span>
          <button type="button" className="btn btn-primary" onClick={() => { setForm(EMPTY_FORM); setAddOpen(true); }}>
            <UserPlus size={16} /> Add Owner Account
          </button>
        </div>
      </div>

      <div className="table-container">
        <div className="table-responsive">
          <table className="table">
            <thead>
              <tr>
                <th>Name</th>
                <th>Email</th>
                <th>Status</th>
                <th style={{ textAlign: 'right' }}>Actions</th>
              </tr>
            </thead>
            <tbody>
              {accounts.length === 0 ? (
                <tr>
                  <td colSpan="4" style={{ textAlign: 'center', color: 'var(--text-muted)', padding: '2.5rem' }}>
                    {loading ? 'Loading owner accounts...' : 'No owner account yet. Add one to let the owner sign in.'}
                  </td>
                </tr>
              ) : accounts.map((a) => (
                <tr key={a.id}>
                  <td style={{ fontWeight: 600 }}>{a.name}</td>
                  <td>
                    <div style={{ display: 'flex', alignItems: 'center', gap: '0.4rem', color: 'var(--text-muted)' }}>
                      <Mail size={14} /> {a.email}
                    </div>
                  </td>
                  <td><span className={`badge ${statusClass(a.status)}`}>{a.status}</span></td>
                  <td style={{ textAlign: 'right' }}>
                    <div style={{ display: 'flex', justifyContent: 'flex-end', gap: '0.5rem', flexWrap: 'wrap' }}>
                      <button type="button" className="btn btn-secondary btn-sm" onClick={() => { setResetAccount(a); setNewPassword(''); }}>
                        <KeyRound size={13} /> Reset Password
                      </button>
                      {a.status === 'ACTIVE' ? (
                        <button type="button" className="btn btn-secondary btn-sm" onClick={() => handleStatus(a, 'SUSPENDED')}>
                          <PauseCircle size={13} /> Suspend
                        </button>
                      ) : (
                        <button type="button" className="btn btn-secondary btn-sm" onClick={() => handleStatus(a, 'ACTIVE')}>
                          <PlayCircle size={13} /> Reactivate
                        </button>
                      )}
                    </div>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </div>

      <Modal
        isOpen={addOpen}
        onClose={() => setAddOpen(false)}
        title="Add Owner Account"
        icon={UserPlus}
        footer={(
          <>
            <button type="button" className="btn btn-secondary" onClick={() => setAddOpen(false)}>Cancel</button>
            <button type="submit" form="addOwnerAccountForm" className="btn btn-primary" disabled={saving}>
              {saving ? 'Creating...' : 'Create Account'}
            </button>
          </>
        )}
      >
        <form id="addOwnerAccountForm" onSubmit={handleAdd}>
          <div className="form-group">
            <label className="form-label">Full Name</label>
            <input type="text" className="form-input" required value={form.name}
              onChange={(e) => setForm({ ...form, name: e.target.value })} />
          </div>
          <div className="form-group">
            <label className="form-label">Email Address</label>
            <input type="email" className="form-input" required value={form.email}
              onChange={(e) => setForm({ ...form, email: e.target.value })} />
          </div>
          <div className="form-group">
            <label className="form-label">Password</label>
            <input type="password" className="form-input" required minLength={MIN_PASSWORD} autoComplete="new-password"
              placeholder={`At least ${MIN_PASSWORD} characters`} value={form.password}
              onChange={(e) => setForm({ ...form, password: e.target.value })} />
          </div>
        </form>
      </Modal>

      <Modal
        isOpen={!!resetAccount}
        onClose={() => setResetAccount(null)}
        title={`Reset password${resetAccount ? ` for ${resetAccount.name}` : ''}`}
        icon={KeyRound}
        footer={(
          <>
            <button type="button" className="btn btn-secondary" onClick={() => setResetAccount(null)}>Cancel</button>
            <button type="submit" form="resetOwnerPasswordForm" className="btn btn-primary" disabled={resetting}>
              {resetting ? 'Saving...' : 'Save Password'}
            </button>
          </>
        )}
      >
        <form id="resetOwnerPasswordForm" onSubmit={handleReset}>
          <div className="form-group">
            <label className="form-label">New Password</label>
            <input type="password" className="form-input" required minLength={MIN_PASSWORD} autoComplete="new-password"
              placeholder={`At least ${MIN_PASSWORD} characters`} value={newPassword}
              onChange={(e) => setNewPassword(e.target.value)} />
          </div>
        </form>
      </Modal>
    </div>
  );
};
