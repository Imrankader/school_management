import test from 'node:test';
import assert from 'node:assert/strict';
import { oracleMonthly, monthlyEquivalent } from '../src/utils/oracleEstimate.js';

const prices = { ocpuHour: 0.9298, gbHour: 0.13947, diskGbMonth: 2.37099, perfUnitMonth: 0.158066 };
const settings = { usdInrRate: 93, oracleFreeOcpuHours: 1500, oracleFreeGbHours: 9000, oracleFreeDiskGb: 200 };

test('Oracle server at full price for 31 days (spec R5)', () => {
  const size = { ocpus: 2, memoryGb: 12, diskGb: 50, vpu: 10, freeAllowance: false };
  assert.equal(oracleMonthly(size, prices, settings, 31).toFixed(2), '2826.31');
});

test('the free allowance takes the small server to zero', () => {
  const size = { ocpus: 2, memoryGb: 12, diskGb: 50, vpu: 10, freeAllowance: true };
  assert.equal(oracleMonthly(size, prices, settings, 31).toFixed(2), '0.00');
});

test('a bigger server pays only for what is above the allowance', () => {
  const size = { ocpus: 4, memoryGb: 24, diskGb: 250, vpu: 10, freeAllowance: true };
  assert.equal(oracleMonthly(size, prices, settings, 31).toFixed(2), '2805.11');
});

test('monthlyEquivalent turns each way of paying into a month', () => {
  assert.equal(monthlyEquivalent({ calcMode: 'MANUAL', billingCycle: 'MONTHLY', amount: 1000, currency: 'INR' }, prices, settings), 1000);
  assert.equal(monthlyEquivalent({ calcMode: 'MANUAL', billingCycle: 'YEARLY', amount: 1200, currency: 'INR' }, prices, settings), 100);
  assert.equal(monthlyEquivalent({ calcMode: 'MANUAL', billingCycle: 'ONE_TIME', amount: 5000, currency: 'INR' }, prices, settings), 0);
  assert.equal(monthlyEquivalent({ calcMode: 'MANUAL', billingCycle: 'MONTHLY', amount: 10, currency: 'USD' }, prices, settings), 930);
  const oracle = { calcMode: 'ORACLE', oracle: { ocpus: 2, memoryGb: 12, diskGb: 50, vpu: 10, freeAllowance: true } };
  assert.equal(monthlyEquivalent(oracle, prices, settings), 0);
});
