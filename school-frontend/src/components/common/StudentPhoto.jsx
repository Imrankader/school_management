import React from 'react';
import { AlertTriangle } from 'lucide-react';

/** Student photo for overview/profile views. Initial-letter placeholder when there is no photo. */
export const StudentPhoto = ({ student, size = 96 }) => {
  const name = student?.name || student?.studentName || '';
  if (student?.photo) {
    return (
      <img
        src={student.photo}
        alt={name}
        style={{
          width: `${size}px`,
          height: `${size}px`,
          borderRadius: 'var(--radius-md)',
          objectFit: 'cover',
          border: '1px solid var(--primary-border)',
          flexShrink: 0,
        }}
      />
    );
  }
  return (
    <div
      style={{
        width: `${size}px`,
        height: `${size}px`,
        borderRadius: 'var(--radius-md)',
        background: 'var(--primary-light)',
        color: 'var(--primary)',
        display: 'flex',
        alignItems: 'center',
        justifyContent: 'center',
        fontSize: `${Math.round(size * 0.4)}px`,
        fontWeight: 700,
        border: '1px solid var(--primary-border)',
        flexShrink: 0,
      }}
    >
      {(name[0] || 'S').toUpperCase()}
    </div>
  );
};

/** Alert shown in a student overview when no photo has been uploaded for that student. */
export const MissingPhotoAlert = ({ student, message = 'Photo not uploaded for this student.' }) => {
  if (!student || student.photo) return null;
  return (
    <div
      role="alert"
      style={{
        display: 'flex',
        alignItems: 'center',
        gap: '0.5rem',
        padding: '0.6rem 0.85rem',
        background: 'var(--warning-light)',
        border: '1px solid var(--warning-border)',
        borderRadius: 'var(--radius-sm)',
        color: 'var(--warning-hover)',
        fontSize: '0.825rem',
        fontWeight: 600,
      }}
    >
      <AlertTriangle size={15} style={{ flexShrink: 0 }} />
      <span>{message}</span>
    </div>
  );
};
