import api from './api';

// The School Management Portal's own API (Tasks 12-13) -- as opposed to
// managementAccountService.js, which is the Super Admin's API for administering
// SCHOOL_MANAGEMENT accounts. Same api-client + ApiResponse unwrapping convention as every
// other service in this project: response.data is the full { success, message, data }
// envelope, and callers check res.success && res.data before using res.data.
export const managementPortalService = {
  getMe: async () => {
    const response = await api.get('/api/management/me');
    return response.data;
  },

  getDashboard: async () => {
    const response = await api.get('/api/management/dashboard');
    return response.data;
  },

  getStudents: async (params) => {
    const response = await api.get('/api/management/students', { params });
    return response.data;
  },

  getStaff: async () => {
    const response = await api.get('/api/management/staff');
    return response.data;
  },

  getAttendance: async (params) => {
    const response = await api.get('/api/management/attendance', { params });
    return response.data;
  },

  getLeave: async () => {
    const response = await api.get('/api/management/leave');
    return response.data;
  },

  getSchedule: async (params) => {
    const response = await api.get('/api/management/schedule', { params });
    return response.data;
  },

  getFinanceSummary: async () => {
    const response = await api.get('/api/management/finance/summary');
    return response.data;
  },

  getFinancePayments: async (params) => {
    const response = await api.get('/api/management/finance/payments', { params });
    return response.data;
  },

  getExams: async () => {
    const response = await api.get('/api/management/examinations');
    return response.data;
  },

  getExamMarks: async (params) => {
    const response = await api.get('/api/management/examinations/marks', { params });
    return response.data;
  },

  getBoardResults: async () => {
    const response = await api.get('/api/management/board-results');
    return response.data;
  },

  getNotifications: async () => {
    const response = await api.get('/api/management/notifications');
    return response.data;
  },

  getSubscription: async () => {
    const response = await api.get('/api/management/subscription');
    return response.data;
  },
};
