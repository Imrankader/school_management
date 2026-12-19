// The Parent portal shows one "Parent Mobile" and, next to it, the other numbers the school has on file
// for the child (father / mother / guardian / login number) as "Alternative Mobile".
// Only real phone numbers are shown: a field that holds an e-mail address or other text is ignored.

/** A phone number: digits with optional + ( ) - . and spaces, 7-15 digits in all; never an e-mail or free text. */
export const isPhoneNumber = (value) => {
  const text = String(value || '').trim();
  if (!/^\+?[\d\s().-]+$/.test(text)) return false;
  const digits = text.replace(/\D/g, '').length;
  return digits >= 7 && digits <= 15;
};

// Compare numbers by their last 10 digits so "+91 98765 43210", "098765 43210" and "9876543210" count as one.
const phoneKey = (value) => String(value || '').replace(/\D/g, '').slice(-10);

export const primaryMobile = (child) =>
  [child.contactNumber, child.phoneNumber, child.fatherMobileNumber].find(isPhoneNumber) || '';

/** e.g. "98765 43210 (Mother), 90000 11111 (Guardian)"; '' when the school has no other phone number. */
export const alternativeMobiles = (child) => {
  const seen = new Set([phoneKey(primaryMobile(child))]);
  const out = [];
  [
    [child.fatherMobileNumber, 'Father'],
    [child.motherMobileNumber, 'Mother'],
    [child.guardianMobileNumber, 'Guardian'],
    [child.phoneNumber, ''],
  ].forEach(([value, who]) => {
    if (!isPhoneNumber(value)) return;
    const key = phoneKey(value);
    if (seen.has(key)) return;
    seen.add(key);
    out.push(`${String(value).trim()}${who ? ` (${who})` : ''}`);
  });
  return out.join(', ');
};
