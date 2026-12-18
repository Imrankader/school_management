// The Parent portal shows one "Parent Mobile" and, next to it, the other numbers the school has on file
// for the child (father / mother / guardian / login number) as "Alternative Mobile".

// Compare numbers by their last 10 digits so "+91 98765 43210", "098765 43210" and "9876543210" count as one.
const phoneKey = (value) => String(value || '').replace(/\D/g, '').slice(-10);

export const primaryMobile = (child) => child.contactNumber || child.phoneNumber || child.fatherMobileNumber || '';

/** e.g. "98765 43210 (Mother), 90000 11111 (Guardian)"; '' when the school has no other number. */
export const alternativeMobiles = (child) => {
  const seen = new Set([phoneKey(primaryMobile(child))]);
  const out = [];
  [
    [child.fatherMobileNumber, 'Father'],
    [child.motherMobileNumber, 'Mother'],
    [child.guardianMobileNumber, 'Guardian'],
    [child.phoneNumber, ''],
  ].forEach(([value, who]) => {
    const key = phoneKey(value);
    if (!key || seen.has(key)) return;
    seen.add(key);
    out.push(`${String(value).trim()}${who ? ` (${who})` : ''}`);
  });
  return out.join(', ');
};
