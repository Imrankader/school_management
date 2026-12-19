import api from './api';

export const authService = {
  login: async (credentials) => {
    // credentials: { email, password }
    const response = await api.post('/api/auth/login', credentials);
    return response.data;
  },

  parentLogin: async (credentials) => {
    // credentials: { phoneNumber, password }
    const response = await api.post('/api/auth/parent-login', credentials);
    return response.data;
  },

  validate: async () => {
    const response = await api.get('/api/auth/validate');
    return response.data;
  },

  getParents: async () => {
    const response = await api.get('/api/auth/parents');
    return response.data;
  },

  createParent: async (parentData) => {
    // parentData: { name, email, password, studentId }
    // Uses dedicated POST /api/auth/parents which enforces role=PARENT and requires studentId
    const response = await api.post('/api/auth/parents', parentData);
    return response.data;
  },

  getStaffAccounts: async () => {
    const response = await api.get('/api/auth/staff');
    return response.data;
  },

  createStaff: async (staffData) => {
    // staffData: { name, email, password, role: 'ADMIN'|'TEACHER', assignedClass, assignedSection }
    // Uses POST /api/auth/register — the backend allows an authenticated ADMIN to create any role.
    const response = await api.post('/api/auth/register', staffData);
    return response.data;
  },

  deleteStaff: async (userId) => {
    const response = await api.delete(`/api/auth/staff/${userId}`);
    return response.data;
  },

  updateStaffClass: async (userId, { assignedClass, assignedSection }) => {
    const response = await api.put(`/api/auth/staff/${userId}/class`, { assignedClass, assignedSection });
    return response.data;
  },

  /** Teacher/Admin: upcoming (next 7 days) staff birthdays of the school -- name, role, day/month only. */
  getStaffBirthdays: async () => {
    const response = await api.get('/api/auth/staff-birthdays');
    return response.data;
  },

  /** Admin: set (yyyy-MM-dd) or clear (empty) a Teacher/Admin's date of birth. */
  updateStaffDateOfBirth: async (userId, dateOfBirth) => {
    const response = await api.put(`/api/auth/staff/${userId}/date-of-birth`, { dateOfBirth: dateOfBirth || '' });
    return response.data;
  },

  getAuditLog: async () => {
    const response = await api.get('/api/auth/audit-log');
    return response.data;
  },

  resetUserPassword: async (userId, newPassword) => {
    const response = await api.put(`/api/auth/users/${userId}/password`, { newPassword });
    return response.data;
  },

  getFeatureToggles: async (role) => {
    const response = await api.get('/api/auth/feature-toggles', { params: { role } });
    return response.data;
  },

  getAllFeatureToggles: async () => {
    const response = await api.get('/api/auth/feature-toggles/all');
    return response.data;
  },

  setFeatureToggle: async (role, moduleKey, enabled) => {
    const response = await api.put('/api/auth/feature-toggles', { role, moduleKey, enabled });
    return response.data;
  },
};
