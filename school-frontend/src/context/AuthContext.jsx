import React, { createContext, useContext, useState, useEffect } from 'react';
import { authService } from '../services/authService';
import { schoolService } from '../services/schoolService';
import { applyTheme, clearTheme, isValidHex, setCachedTheme } from '../utils/theme';

const AuthContext = createContext(null);

// Reads the signed-in user's school theme and paints it. Super Admin belongs to no school, so
// always gets the default. The owner (BUSINESS_OWNER) belongs to no school either. A failed request keeps whatever theme is already showing.
const syncSchoolTheme = async (role) => {
  if (role === 'SUPER_ADMIN' || role === 'BUSINESS_OWNER') {
    setCachedTheme(null);
    clearTheme();
    return;
  }
  try {
    const res = await schoolService.getOwnTheme();
    if (res?.success) {
      const color = isValidHex(res.data?.themeColor) ? res.data.themeColor : null;
      setCachedTheme(color);
      applyTheme(color);
    }
  } catch {
    // keep the cached theme
  }
};

// Never let a slow theme lookup hold up the sign-in itself.
const syncSchoolThemeBriefly = (role) =>
  Promise.race([syncSchoolTheme(role), new Promise((resolve) => setTimeout(resolve, 1500))]);

export const AuthProvider = ({ children }) => {
  const [user, setUser] = useState(null);
  const [loading, setLoading] = useState(true);

  useEffect(() => {
    // Check saved session on mount
    const token = localStorage.getItem('token');
    const storedUser = localStorage.getItem('user');

    if (token && storedUser) {
      try {
        const parsed = JSON.parse(storedUser);
        setUser(parsed);
        syncSchoolTheme(parsed.role);
      } catch (err) {
        console.error('Failed to parse stored user', err);
        localStorage.removeItem('token');
        localStorage.removeItem('user');
      }
    }
    setLoading(false);
  }, []);

  const login = async (credentials) => {
    const res = await authService.login(credentials);
    if (res.success && res.data) {
      const authData = res.data;
      const userInfo = {
        userId: authData.userId,
        name: authData.name,
        email: authData.email,
        role: authData.role,
        studentId: authData.studentId ?? null,   // PARENT role only, null for others
        schoolId: authData.schoolId ?? null,     // null only for SUPER_ADMIN
      };
      localStorage.setItem('token', authData.token);
      localStorage.setItem('user', JSON.stringify(userInfo));
      await syncSchoolThemeBriefly(userInfo.role);
      setUser(userInfo);
      return userInfo;
    } else {
      throw new Error(res.message || 'Login failed');
    }
  };

  const parentLogin = async (credentials) => {
    const res = await authService.parentLogin(credentials);
    if (res.success && res.data) {
      const authData = res.data;
      const userInfo = {
        userId: authData.userId,
        name: authData.name,
        email: authData.email,
        role: authData.role,
        studentId: authData.studentId ?? null,
        schoolId: authData.schoolId ?? null,
      };
      localStorage.setItem('token', authData.token);
      localStorage.setItem('user', JSON.stringify(userInfo));
      await syncSchoolThemeBriefly(userInfo.role);
      setUser(userInfo);
      return userInfo;
    } else {
      throw new Error(res.message || 'Login failed');
    }
  };

  const logout = () => {
    localStorage.removeItem('token');
    localStorage.removeItem('user');
    setCachedTheme(null);
    clearTheme();
    setUser(null);
    window.location.href = '/login';
  };

  const value = {
    user,
    loading,
    isAuthenticated: !!user,
    isSuperAdmin: user?.role === 'SUPER_ADMIN',
    isAdmin: user?.role === 'ADMIN',
    isTeacher: user?.role === 'TEACHER',
    isParent: user?.role === 'PARENT',
    login,
    parentLogin,
    logout,
  };

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
};

export const useAuth = () => {
  const context = useContext(AuthContext);
  if (!context) {
    throw new Error('useAuth must be used within an AuthProvider');
  }
  return context;
};
