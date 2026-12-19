import React, { useEffect, useState } from 'react';
import { managementPortalService } from '../../services/managementPortalService';

// Read-only Staff page (business-modules plan, Task 2) -- list view, no edit controls.
export const ManagementStaffPage = () => {
  const [rows, setRows] = useState([]);
  const [loading, setLoading] = useState(true);

  useEffect(() => {
    let active = true;
    managementPortalService.getStaff()
      .then((res) => {
        if (!active) return;
        if (res.success && res.data) {
          setRows(res.data);
        }
      })
      .catch(() => {})
      .finally(() => {
        if (active) setLoading(false);
      });
    return () => {
      active = false;
    };
  }, []);

  return (
    <div>
      <section style={{ marginBottom: '1.5rem' }}>
        <h1 style={{ fontSize: '1.25rem', fontWeight: 700, color: 'var(--text-main)' }}>Staff</h1>
      </section>

      <div className="table-container">
        <div className="table-responsive">
          <table className="table">
            <thead>
              <tr>
                <th>Name</th>
                <th>Email</th>
                <th>Role</th>
                <th>Assigned Class</th>
                <th>Assigned Section</th>
              </tr>
            </thead>
            <tbody>
              {!loading && rows.map((staff) => (
                <tr key={staff.id}>
                  <td>{staff.name}</td>
                  <td>{staff.email}</td>
                  <td>{staff.role}</td>
                  <td>{staff.assignedClass || '-'}</td>
                  <td>{staff.assignedSection || '-'}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
        {!loading && rows.length === 0 && (
          <div className="empty-state">
            <div className="empty-state-title">No staff found</div>
          </div>
        )}
      </div>
    </div>
  );
};
