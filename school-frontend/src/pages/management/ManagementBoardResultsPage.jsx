import React, { useEffect, useState } from 'react';
import { RefreshCw } from 'lucide-react';
import { managementPortalService } from '../../services/managementPortalService';
import { useAuth } from '../../context/AuthContext';
import { BoardResultsView } from '../../components/common/BoardResultsView';

// Read-only Board Results page, laid out exactly like the Admin Board Results page: it reuses the
// same BoardResultsView (this school's own results first, then results other schools shared in).
// The management endpoint returns the same data as the Admin one (AcademicService#getAllBoardResults).
export const ManagementBoardResultsPage = () => {
  const [results, setResults] = useState([]);
  const [loading, setLoading] = useState(true);
  const { user } = useAuth();

  const loadResults = () => {
    setLoading(true);
    managementPortalService.getBoardResults()
      .then((res) => {
        if (res.success && res.data) setResults(res.data);
      })
      .catch(() => {})
      .finally(() => setLoading(false));
  };

  useEffect(() => {
    loadResults();
  }, []);

  return (
    <div>
      <div className="page-header" style={{ marginBottom: '1.25rem' }}>
        <div>
          <h1 className="page-title">Board Results</h1>
          <p className="page-subtitle">Class X / XII board exam results — entered by Super Admin, view-only here.</p>
        </div>
        <button type="button" className="btn btn-secondary btn-sm" onClick={loadResults} disabled={loading}>
          <RefreshCw size={13} className={loading ? 'animate-spin' : ''} /> Refresh
        </button>
      </div>

      <BoardResultsView results={results} loading={loading} ownSchoolId={user?.schoolId} />
    </div>
  );
};
