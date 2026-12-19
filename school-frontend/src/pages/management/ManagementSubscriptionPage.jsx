import React, { useEffect, useState } from 'react';
import { managementPortalService } from '../../services/managementPortalService';

// Read-only Subscription page (business-modules plan, Task 9): a read-only card, no edit control
// anywhere in this file -- SchoolService.updateSubscription is never called from here.
export const ManagementSubscriptionPage = () => {
  const [school, setSchool] = useState(null);

  useEffect(() => {
    managementPortalService.getSubscription()
      .then((res) => {
        if (res.success && res.data) setSchool(res.data);
      })
      .catch(() => {});
  }, []);

  return (
    <div>
      <section style={{ marginBottom: '1.5rem' }}>
        <h1 style={{ fontSize: '1.25rem', fontWeight: 700, color: 'var(--text-main)' }}>Subscription</h1>
      </section>

      <div className="stat-card" style={{ maxWidth: '420px', display: 'block' }}>
        <div style={{ marginBottom: '0.75rem' }}>
          <div className="stat-label">Plan</div>
          <div className="stat-value" style={{ fontSize: '1.125rem' }}>{school?.planType || '-'}</div>
        </div>
        <div style={{ marginBottom: '0.75rem' }}>
          <div className="stat-label">Subscription Start</div>
          <div className="stat-value" style={{ fontSize: '1rem' }}>{school?.subscriptionStart || '-'}</div>
        </div>
        <div>
          <div className="stat-label">Subscription End</div>
          <div className="stat-value" style={{ fontSize: '1rem' }}>{school?.subscriptionEnd || '-'}</div>
        </div>
      </div>
    </div>
  );
};
