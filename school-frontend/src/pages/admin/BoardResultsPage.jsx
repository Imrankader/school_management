import React, { useState, useEffect } from 'react';
import { academicService } from '../../services/academicService';
import { useAuth } from '../../context/AuthContext';
import { useToast } from '../../context/ToastContext';
import { Breadcrumb } from '../../components/common/Breadcrumb';
import { BoardResultsView } from '../../components/common/BoardResultsView';
import { RefreshCw } from 'lucide-react';

/**
 * Admin's read-only view of Board Results. Entry/edit stays Super Admin-only (per standing
 * decision), but the school that owns the data should still be able to see it — split into this
 * school's own results (ranked and counted on their own) and anything other schools shared in.
 */
export const BoardResultsPage = () => {
  const [results, setResults] = useState([]);
  const [loading, setLoading] = useState(true);
  const { user } = useAuth();
  const { addToast } = useToast();

  useEffect(() => {
    loadResults();
  }, []);

  const loadResults = async () => {
    try {
      setLoading(true);
      const res = await academicService.getBoardResults();
      if (res.success && res.data) setResults(res.data);
    } catch {
      addToast('Failed to load board results', 'error');
    } finally {
      setLoading(false);
    }
  };

  return (
    <div>
      <Breadcrumb items={[{ label: 'Board Results' }]} />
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
