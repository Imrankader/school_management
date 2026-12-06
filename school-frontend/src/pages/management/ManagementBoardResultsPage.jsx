import React, { useEffect, useState } from 'react';
import { managementPortalService } from '../../services/managementPortalService';

// Read-only Board Results page (business-modules plan, Task 7) -- results table, following the
// existing Admin Board Results view's columns. Already includes results shared with this
// school, same as the Admin view -- no client-side filtering here either.
export const ManagementBoardResultsPage = () => {
  const [rows, setRows] = useState([]);
  const [loading, setLoading] = useState(true);

  useEffect(() => {
    managementPortalService.getBoardResults()
      .then((res) => {
        if (res.success && res.data) setRows(res.data);
      })
      .catch(() => {})
      .finally(() => setLoading(false));
  }, []);

  return (
    <div>
      <section style={{ marginBottom: '1.5rem' }}>
        <h1 style={{ fontSize: '1.25rem', fontWeight: 700, color: 'var(--text-main)' }}>Board Results</h1>
      </section>

      <div className="table-container">
        <div className="table-responsive">
          <table className="table">
            <thead>
              <tr><th>Student</th><th>Board</th><th>Standard</th><th>Academic Year</th><th>Total Marks</th></tr>
            </thead>
            <tbody>
              {!loading && rows.map((r) => (
                <tr key={r.id}>
                  <td>{r.studentName}</td>
                  <td>{r.board}</td>
                  <td>{r.standard}</td>
                  <td>{r.academicYear}</td>
                  <td>{r.totalMarks}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
        {!loading && rows.length === 0 && (
          <div className="empty-state">
            <div className="empty-state-title">No board results found</div>
          </div>
        )}
      </div>
    </div>
  );
};
