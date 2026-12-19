import React, { useState, useEffect } from 'react';
import { schoolService } from '../../services/schoolService';
import { useToast } from '../../context/ToastContext';
import { Modal } from '../../components/common/Modal';
import { Breadcrumb } from '../../components/common/Breadcrumb';
import { Building2, Plus, Search, Settings, ToggleLeft, ToggleRight, Trash2, Eye, EyeOff } from 'lucide-react';

const EMPTY_FORM = { name: '', adminName: '', adminEmail: '', adminPassword: '' };

export const AddSchoolPage = () => {
  const [schools, setSchools] = useState([]);
  const [loading, setLoading] = useState(true);
  const [search, setSearch] = useState('');

  const [addModalOpen, setAddModalOpen] = useState(false);
  const [form, setForm] = useState(EMPTY_FORM);
  const [saving, setSaving] = useState(false);

  const [modulesSchool, setModulesSchool] = useState(null);
  const [modules, setModules] = useState([]);
  const [modulesLoading, setModulesLoading] = useState(false);
  const [savingKey, setSavingKey] = useState(null);
  const [deletingId, setDeletingId] = useState(null);
  const [showPassword, setShowPassword] = useState(false);

  const { addToast } = useToast();

  useEffect(() => {
    load();
  }, []);

  const load = async () => {
    try {
      setLoading(true);
      const res = await schoolService.listSchools();
      setSchools(res.success && res.data ? [...res.data].sort((a, b) => (a.name || '').localeCompare(b.name || '')) : []);
    } catch {
      addToast('Failed to load schools', 'error');
    } finally {
      setLoading(false);
    }
  };

  const handleOpenAdd = () => {
    setForm(EMPTY_FORM);
    setShowPassword(false);
    setAddModalOpen(true);
  };

  const handleAddSchool = async (e) => {
    e.preventDefault();
    if (!form.name.trim() || !form.adminName.trim() || !form.adminEmail.trim()) {
      addToast('School name, admin name and admin email are required.', 'warning');
      return;
    }
    if (!form.adminPassword || form.adminPassword.trim().length < 4) {
      addToast('Password must be at least 4 characters.', 'warning');
      return;
    }
    setSaving(true);
    try {
      await schoolService.createSchool({
        name: form.name.trim(),
        adminName: form.adminName.trim(),
        adminEmail: form.adminEmail.trim(),
        adminPassword: form.adminPassword.trim(),
      });
      addToast(`School "${form.name.trim()}" created.`, 'success');
      setAddModalOpen(false);
      load();
    } catch (err) {
      addToast(err.response?.data?.message || 'Failed to create school', 'error');
    } finally {
      setSaving(false);
    }
  };

  const handleDeleteSchool = async (school) => {
    const typed = window.prompt(
      `This permanently deletes "${school.name}" and its admin/staff login accounts — this cannot be undone.\n\nType the school name to confirm:`
    );
    if (typed === null) return;
    if (typed.trim() !== school.name) {
      addToast('School name did not match — deletion cancelled.', 'warning');
      return;
    }
    setDeletingId(school.id);
    try {
      await schoolService.deleteSchool(school.id);
      addToast(`School "${school.name}" deleted.`, 'success');
      load();
    } catch (err) {
      addToast(err.response?.data?.message || 'Failed to delete school', 'error');
    } finally {
      setDeletingId(null);
    }
  };

  const handleOpenModules = async (school) => {
    setModulesSchool(school);
    setModulesLoading(true);
    try {
      const res = await schoolService.getModules(school.id);
      setModules(res.success && res.data ? res.data : []);
    } catch {
      addToast('Failed to load module access', 'error');
    } finally {
      setModulesLoading(false);
    }
  };

  const handleToggleModule = async (m) => {
    const nextEnabled = !m.enabled;
    setSavingKey(m.moduleKey);
    setModules((prev) => prev.map((x) => (x.moduleKey === m.moduleKey ? { ...x, enabled: nextEnabled } : x)));
    try {
      await schoolService.setModule(modulesSchool.id, m.moduleKey, nextEnabled);
    } catch {
      setModules((prev) => prev.map((x) => (x.moduleKey === m.moduleKey ? { ...x, enabled: m.enabled } : x)));
      addToast('Failed to update module access', 'error');
    } finally {
      setSavingKey(null);
    }
  };

  const filtered = schools.filter((s) =>
    s.name.toLowerCase().includes(search.toLowerCase()) ||
    (s.adminEmail || '').toLowerCase().includes(search.toLowerCase())
  );

  return (
    <div>
      <Breadcrumb items={[{ label: 'Add School' }]} />
      <div className="page-header" style={{ marginBottom: '1.25rem', display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
        <div>
          <h1 className="page-title">Add School</h1>
          <p className="page-subtitle">Create a school login and control which modules it can see.</p>
        </div>
        <button className="btn btn-primary" onClick={handleOpenAdd}>
          <Plus size={16} /> Add School
        </button>
      </div>

      <div className="card">
        <div style={{ padding: '0.75rem 1rem', borderBottom: '1px solid var(--border-color)' }}>
          <div style={{ position: 'relative', maxWidth: '320px' }}>
            <Search size={15} style={{ position: 'absolute', left: '0.65rem', top: '50%', transform: 'translateY(-50%)', color: 'var(--text-muted)', pointerEvents: 'none' }} />
            <input
              className="form-input"
              style={{ paddingLeft: '2rem' }}
              placeholder="Search by school name or user ID…"
              value={search}
              onChange={(e) => setSearch(e.target.value)}
            />
          </div>
        </div>
        <div className="table-container">
          <table className="table">
            <thead>
              <tr>
                <th>School Name</th>
                <th>Admin Login (User ID)</th>
                <th>Plan</th>
                <th>Status</th>
                <th style={{ textAlign: 'right' }}>Action</th>
              </tr>
            </thead>
            <tbody>
              {loading ? (
                <tr><td colSpan={5} style={{ textAlign: 'center', color: 'var(--text-muted)' }}>Loading...</td></tr>
              ) : filtered.length === 0 ? (
                <tr><td colSpan={5} style={{ textAlign: 'center', color: 'var(--text-muted)' }}>{schools.length === 0 ? 'No schools yet.' : 'No schools match your search.'}</td></tr>
              ) : filtered.map((s) => (
                <tr key={s.id}>
                  <td style={{ fontWeight: 600 }}>{s.name}</td>
                  <td>{s.adminEmail || '—'}</td>
                  <td>{s.planType}</td>
                  <td>
                    {s.active
                      ? <span className="badge badge-success">Active</span>
                      : <span className="badge badge-secondary">Inactive</span>}
                  </td>
                  <td style={{ textAlign: 'right' }}>
                    <div style={{ display: 'inline-flex', gap: '0.4rem' }}>
                      <button className="btn btn-sm btn-secondary" onClick={() => handleOpenModules(s)}>
                        <Settings size={14} /> Modules
                      </button>
                      <button
                        className="btn btn-sm btn-danger"
                        onClick={() => handleDeleteSchool(s)}
                        disabled={deletingId === s.id}
                        title="Delete school"
                      >
                        <Trash2 size={14} /> {deletingId === s.id ? 'Deleting...' : 'Delete'}
                      </button>
                    </div>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </div>

      <Modal
        isOpen={addModalOpen}
        onClose={() => setAddModalOpen(false)}
        title="Add School"
        icon={Building2}
        footer={(
          <>
            <button className="btn btn-secondary" onClick={() => setAddModalOpen(false)} disabled={saving}>Cancel</button>
            <button className="btn btn-primary" onClick={handleAddSchool} disabled={saving}>
              {saving ? 'Creating...' : 'Create School'}
            </button>
          </>
        )}
      >
        <form onSubmit={handleAddSchool} style={{ display: 'flex', flexDirection: 'column', gap: '0.9rem' }}>
          <div className="form-group">
            <label>School Name</label>
            <input className="form-input" value={form.name} onChange={(e) => setForm({ ...form, name: e.target.value })} placeholder="e.g. Sunrise Public School" />
          </div>
          <div className="form-group">
            <label>Admin Name</label>
            <input className="form-input" value={form.adminName} onChange={(e) => setForm({ ...form, adminName: e.target.value })} placeholder="School Admin's name" />
          </div>
          <div className="form-group">
            <label>User ID (Login Email)</label>
            <input className="form-input" type="email" value={form.adminEmail} onChange={(e) => setForm({ ...form, adminEmail: e.target.value })} placeholder="admin@school.com" />
          </div>
          <div className="form-group">
            <label>Password</label>
            <div style={{ position: 'relative' }}>
              <input
                className="form-input"
                type={showPassword ? 'text' : 'password'}
                value={form.adminPassword}
                onChange={(e) => setForm({ ...form, adminPassword: e.target.value })}
                placeholder="Minimum 4 characters"
                style={{ paddingRight: '2.5rem' }}
              />
              <button
                type="button"
                onClick={() => setShowPassword(!showPassword)}
                style={{
                  position: 'absolute',
                  right: '0.8rem',
                  top: '50%',
                  transform: 'translateY(-50%)',
                  background: 'none',
                  border: 'none',
                  color: 'var(--text-muted)',
                  cursor: 'pointer',
                  padding: 0,
                  display: 'flex',
                  alignItems: 'center',
                }}
                title={showPassword ? 'Hide password' : 'Show password'}
              >
                {showPassword ? <EyeOff size={18} /> : <Eye size={18} />}
              </button>
            </div>
          </div>
        </form>
      </Modal>

      <Modal
        isOpen={!!modulesSchool}
        onClose={() => setModulesSchool(null)}
        title={modulesSchool ? `Modules — ${modulesSchool.name}` : 'Modules'}
        icon={Settings}
        maxWidth="620px"
      >
        {modulesLoading ? (
          <div style={{ textAlign: 'center', color: 'var(--text-muted)', padding: '1rem' }}>Loading...</div>
        ) : (
          <div className="table-container">
            <table className="table">
              <thead>
                <tr>
                  <th>Module</th>
                  <th>Status</th>
                  <th style={{ textAlign: 'right' }}>Action</th>
                </tr>
              </thead>
              <tbody>
                {modules.map((m) => (
                  <tr key={m.moduleKey}>
                    <td style={{ fontWeight: 600 }}>{m.label}</td>
                    <td>
                      {m.enabled
                        ? <span className="badge badge-success">Enabled</span>
                        : <span className="badge badge-secondary">Disabled</span>}
                    </td>
                    <td style={{ textAlign: 'right' }}>
                      <button
                        className={`btn btn-sm ${m.enabled ? 'btn-secondary' : 'btn-primary'}`}
                        onClick={() => handleToggleModule(m)}
                        disabled={savingKey === m.moduleKey}
                      >
                        {m.enabled
                          ? <><ToggleLeft size={14} /> Disable</>
                          : <><ToggleRight size={14} /> Enable</>}
                      </button>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </Modal>
    </div>
  );
};
