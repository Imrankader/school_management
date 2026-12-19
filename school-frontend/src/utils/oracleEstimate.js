// A browser-side estimate of an Oracle server's monthly price, only to show "before and after" in the
// Move to Oracle dialog. The real figure is always calculated by the server (spec R5); this uses the same
// formula for a whole month, with the same free allowance numbers from the settings.

const num = (v) => Number(v) || 0;

/** Rupees for `days` days of the server (default one normal 30-day month). */
export const oracleMonthly = (size, prices, settings, days = 30) => {
  const hours = days * 24;
  const free = !!size.freeAllowance;
  const ocpu = Math.max(0, num(size.ocpus) * hours - (free ? num(settings.oracleFreeOcpuHours) : 0)) * num(prices.ocpuHour);
  const memory = Math.max(0, num(size.memoryGb) * hours - (free ? num(settings.oracleFreeGbHours) : 0)) * num(prices.gbHour);
  const diskPrice = num(prices.diskGbMonth) + num(size.vpu) * num(prices.perfUnitMonth);
  const disk = Math.max(0, num(size.diskGb) - (free ? num(settings.oracleFreeDiskGb) : 0)) * diskPrice;
  return Math.round((ocpu + memory + disk) * 100) / 100;
};

/** What a cost comes to in a normal month. One-time costs are not monthly and give 0. */
export const monthlyEquivalent = (cost, prices, settings) => {
  if (cost.calcMode === 'ORACLE') return cost.oracle ? oracleMonthly(cost.oracle, prices, settings) : 0;
  let perMonth = 0;
  if (cost.billingCycle === 'MONTHLY') perMonth = num(cost.amount);
  else if (cost.billingCycle === 'YEARLY') perMonth = num(cost.amount) / 12;
  const rupees = cost.currency === 'USD' ? perMonth * num(settings.usdInrRate) : perMonth;
  return Math.round(rupees * 100) / 100;
};
