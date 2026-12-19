import api from './api';

// Super Admin management of BUSINESS_OWNER accounts: /api/auth/owner-accounts.
export const ownerAccountService = {
  list: async () => (await api.get('/api/auth/owner-accounts')).data,
  // body: { name, email, password }
  create: async (body) => (await api.post('/api/auth/owner-accounts', body)).data,
  // status: 'ACTIVE' | 'SUSPENDED'
  setStatus: async (id, status) => (await api.patch(`/api/auth/owner-accounts/${id}/status`, { status })).data,
  resetPassword: async (id, newPassword) => (await api.put(`/api/auth/owner-accounts/${id}/password`, { newPassword })).data,
};
