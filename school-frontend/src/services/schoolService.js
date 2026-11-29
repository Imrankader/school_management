import api from './api';

export const schoolService = {
  listSchools: async () => {
    const response = await api.get('/api/auth/schools');
    return response.data;
  },

  /** ADMIN: read-only view of the caller's own school's subscription. */
  getOwnSchool: async () => {
    const response = await api.get('/api/auth/schools/me');
    return response.data;
  },

  /** ADMIN: the module toggles for the caller's own school. */
  getOwnModules: async () => {
    const response = await api.get('/api/auth/schools/me/modules');
    return response.data;
  },

  /** Any school role: the colour theme the caller's school has chosen ({ themeColor } or null = default). */
  getOwnTheme: async () => {
    const response = await api.get('/api/auth/schools/me/theme');
    return response.data;
  },

  /** ADMIN: set the school's theme colour (#rrggbb), or null to go back to the default. */
  updateOwnTheme: async (themeColor) => {
    const response = await api.put('/api/auth/schools/me/theme', { themeColor });
    return response.data;
  },

  createSchool: async (schoolData) => {
    // schoolData: { name, adminName, adminEmail, adminPassword, subscriptionStart, subscriptionEnd, planType }
    const response = await api.post('/api/auth/schools', schoolData);
    return response.data;
  },

  deleteSchool: async (schoolId) => {
    const response = await api.delete(`/api/auth/schools/${schoolId}`);
    return response.data;
  },

  updateSubscription: async (schoolId, subscriptionData) => {
    // subscriptionData: { subscriptionStart, subscriptionEnd, planType, active }
    const response = await api.put(`/api/auth/schools/${schoolId}/subscription`, subscriptionData);
    return response.data;
  },

  getModules: async (schoolId) => {
    const response = await api.get(`/api/auth/schools/${schoolId}/modules`);
    return response.data;
  },

  setModule: async (schoolId, moduleKey, enabled) => {
    const response = await api.put(`/api/auth/schools/${schoolId}/modules`, { moduleKey, enabled });
    return response.data;
  },
};
