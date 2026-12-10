import api from './api';

export const notificationService = {
  /** Admin: Send a new notification */
  sendNotification: async (data) => {
    // data: { date, audience, message }
    const response = await api.post('/api/notifications', data);
    return response.data;
  },

  /** Admin: Get all notification history */
  getHistory: async () => {
    const response = await api.get('/api/notifications/history');
    return response.data;
  },

  /** Student/Teacher: Get my applicable notifications. className is needed for Parent/Student
   *  portals so class-targeted broadcasts can be matched (ignored for Teacher/Admin). */
  getMyNotifications: async (className) => {
    const response = await api.get('/api/notifications/my', { params: className ? { className } : {} });
    return response.data;
  },

  /** Daily Schedule alerts only (they never appear in the Notifications lists above).
   *  Admin reads the school-wide history; Teacher/Parent read their own (className for Parent). */
  getScheduleUpdates: async ({ admin = false, className } = {}) => {
    const response = admin
      ? await api.get('/api/notifications/history', { params: { category: 'SCHEDULE' } })
      : await api.get('/api/notifications/my', { params: { category: 'SCHEDULE', ...(className ? { className } : {}) } });
    return response.data;
  },

  /** Admin: Edit the message of a previously sent notification */
  updateNotification: async (id, message) => {
    const response = await api.put(`/api/notifications/${id}`, { message });
    return response.data;
  },
};
