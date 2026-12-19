import api from './api';

// The owner's own API (/api/business). Same convention as every other service: each call returns the
// full { success, message, data } envelope, and callers check res.success && res.data.
const monthParams = (month) => (month ? { params: { month } } : undefined);

export const businessService = {
  getMe: async () => (await api.get('/api/business/me')).data,
  getOverview: async (month) => (await api.get('/api/business/overview', monthParams(month))).data,
  getSchools: async (month) => (await api.get('/api/business/schools', monthParams(month))).data,
  // body: { agreedAnnualPrice, setupFee, startDate, endDate, note }
  saveContract: async (schoolId, body) => (await api.put(`/api/business/schools/${schoolId}/contract`, body)).data,

  getPayments: async () => (await api.get('/api/business/payments')).data,
  // body: { schoolId, amount, type, paidOn, method, note }
  addPayment: async (body) => (await api.post('/api/business/payments', body)).data,
  voidPayment: async (id, reason) => (await api.post(`/api/business/payments/${id}/void`, { reason })).data,

  getPlans: async () => (await api.get('/api/business/plans')).data,
  savePlans: async (plans) => (await api.put('/api/business/plans', plans)).data,

  getCosts: async (month) => (await api.get('/api/business/costs', monthParams(month))).data,
  addCost: async (body) => (await api.post('/api/business/costs', body)).data,
  updateCost: async (id, body) => (await api.put(`/api/business/costs/${id}`, body)).data,
  // body: { amount, currency, note }
  saveBill: async (costId, month, body) => (await api.put(`/api/business/costs/${costId}/bills/${month}`, body)).data,
  deleteBill: async (costId, month) => (await api.delete(`/api/business/costs/${costId}/bills/${month}`)).data,
  // body: { date, ocpus, memoryGb, diskGb, vpu, freeAllowance, endCostIds }
  moveToOracle: async (body) => (await api.post('/api/business/costs/move-to-oracle', body)).data,

  getOraclePrices: async () => (await api.get('/api/business/oracle-prices')).data,
  refreshOraclePrices: async () => (await api.post('/api/business/oracle-prices/refresh')).data,

  getSettings: async () => (await api.get('/api/business/settings')).data,
  saveSettings: async (body) => (await api.put('/api/business/settings', body)).data,

  // schools: "10,25,50"
  getProjection: async (schools) => (await api.get('/api/business/projection', { params: { schools } })).data,
  measureUsage: async () => (await api.post('/api/business/usage/measure')).data,
};
