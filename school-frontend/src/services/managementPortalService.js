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

  getStudentSections: async (className) => {
    const response = await api.get('/api/management/students/sections', { params: { className } });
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

  getFinanceStudents: async (params) => {
    const response = await api.get('/api/management/finance/students', { params });
    return response.data;
  },

  getFinanceCollection: async (params) => {
    const response = await api.get('/api/management/finance/collection', { params });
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

  getScheduleUpdates: async () => {
    const response = await api.get('/api/management/schedule/updates');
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

  // Report Centre: fetches the PDF/Excel as a blob and hands it to the browser as a file save.
  // Empty filter values are dropped so the server sees only filters the user actually set.
  downloadReport: async (reportType, format, filters = {}) => {
    const params = { format };
    Object.entries(filters).forEach(([key, value]) => {
      if (value) params[key] = value;
    });
    const response = await api.get(`/api/management/reports/${reportType}`, { params, responseType: 'blob' });
    const extension = format === 'pdf' ? 'pdf' : 'xlsx';
    const filename = `${reportType}-${format}-${new Date().toISOString().slice(0, 10)}.${extension}`;
    const url = window.URL.createObjectURL(response.data);
    const link = document.createElement('a');
    link.href = url;
    link.setAttribute('download', filename);
    document.body.appendChild(link);
    link.click();
    link.remove();
    window.URL.revokeObjectURL(url);
  },
};
