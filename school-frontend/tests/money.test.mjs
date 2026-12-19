import test from 'node:test';
import assert from 'node:assert/strict';
import { rupees, bytes, monthLabel, currentMonth, addMonths } from '../src/utils/money.js';

test('rupees uses Indian grouping and drops zero paise', () => {
  assert.equal(rupees(45360), '₹45,360');
  assert.equal(rupees(1234567.5), '₹12,34,567.50');
  assert.equal(rupees(0), '₹0');
  assert.equal(rupees('18000.00'), '₹18,000');
});

test('rupees shows a minus before the rupee sign', () => {
  assert.equal(rupees(-500), '-₹500');
  assert.equal(rupees(-1234.5), '-₹1,234.50');
});

test('rupees shows a dash when there is no number', () => {
  assert.equal(rupees(null), '–');
  assert.equal(rupees(undefined), '–');
  assert.equal(rupees('abc'), '–');
});

test('bytes picks a readable unit', () => {
  assert.equal(bytes(0), '0 KB');
  assert.equal(bytes(1536), '1.5 KB');
  assert.equal(bytes(52428800), '50 MB');
  assert.equal(bytes(3 * 1024 * 1024 * 1024), '3 GB');
  assert.equal(bytes(null), '–');
});

test('monthLabel writes the month in words', () => {
  assert.equal(monthLabel('2026-12'), 'December 2026');
  assert.equal(monthLabel('2027-01'), 'January 2027');
  assert.equal(monthLabel('nonsense'), 'nonsense');
});

test('addMonths moves across a year end', () => {
  assert.equal(addMonths('2026-12', 1), '2027-01');
  assert.equal(addMonths('2026-01', -1), '2025-12');
  assert.equal(addMonths('2026-05', 0), '2026-05');
});

test('currentMonth looks like yyyy-MM', () => {
  assert.match(currentMonth(), /^\d{4}-\d{2}$/);
});

test('rupeesShort keeps chart labels short', async () => {
  const { rupeesShort } = await import('../src/utils/money.js');
  assert.equal(rupeesShort(0), '₹0');
  assert.equal(rupeesShort(950), '₹950');
  assert.equal(rupeesShort(1500), '₹1.5K');
  assert.equal(rupeesShort(250000), '₹2.5L');
  assert.equal(rupeesShort(20000000), '₹2Cr');
  assert.equal(rupeesShort(-1500), '-₹1.5K');
  assert.equal(rupeesShort(null), '–');
});
