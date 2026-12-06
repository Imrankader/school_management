import api from './api';

// Super Admin management of SCHOOL_MANAGEMENT accounts (Correspondent/Chairman/Owner/etc.).
// Thin wrappers over /api/auth/management-accounts* (Tasks 5-8), following the same
// api-client + ApiResponse unwrapping convention as schoolService.js/authService.js.
export const managementAccountService = {
  create: async (accountData) => {
    // accountData: { name, email, password, schoolId, designation, customDesignation }
    const response = await api.post('/api/auth/management-accounts', accountData);
    return response.data;
  },

  list: async (schoolId) => {
    const response = await api.get('/api/auth/management-accounts', { params: { schoolId } });
    return response.data;
  },

  update: async (id, accountData) => {
    // accountData: { name, email, designation, customDesignation }
    const response = await api.put(`/api/auth/management-accounts/${id}`, accountData);
    return response.data;
  },

  setStatus: async (id, status) => {
    // status: 'ACTIVE' | 'SUSPENDED' | 'REVOKED'
    const response = await api.patch(`/api/auth/management-accounts/${id}/status`, { status });
    return response.data;
  },

  resetPassword: async (id, newPassword) => {
    const response = await api.put(`/api/auth/management-accounts/${id}/password`, { newPassword });
    return response.data;
  },

  getPermissions: async (id) => {
    // Returns an array of exactly 17 { permissionKey, allowed } objects (Task 8) — one per
    // known key, allowed=false for any key with no stored grant.
    const response = await api.get(`/api/auth/management-accounts/${id}/permissions`);
    return response.data;
  },

  setPermissions: async (id, permissions) => {
    // permissions: array of { permissionKey, allowed }. The backend only upserts keys present
    // in the array and does NOT clear keys absent from it, so callers must always submit the
    // full set of 17 keys (checked and unchecked alike).
    const response = await api.put(`/api/auth/management-accounts/${id}/permissions`, permissions);
    return response.data;
  },
};
