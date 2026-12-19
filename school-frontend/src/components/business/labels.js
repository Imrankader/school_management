// Plain-English names for the values the owner API sends.
export const CATEGORY_LABEL = {
  SERVER: 'Server',
  DATABASE: 'Database',
  WEBSITE: 'Website',
  DOMAIN: 'Domain',
  SUPPORT: 'Support',
  OTHER: 'Other',
};

export const PAYMENT_TYPE_LABEL = {
  SUBSCRIPTION: 'Subscription',
  SETUP: 'Setup fee',
  TRAINING: 'Training',
  MIGRATION: 'Migration',
  OTHER: 'Other',
};

export const SCHOOL_STATUS = {
  NO_PRICE: { text: 'No price yet', badge: 'badge-secondary' },
  PROFIT: { text: 'Profit', badge: 'badge-success' },
  LOSS: { text: 'Loss', badge: 'badge-danger' },
};

/** The message the server wrote for a failed request, or a fallback sentence. */
export const errorText = (err, fallback) => err?.response?.data?.message || fallback;
