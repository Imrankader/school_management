package com.school.app.business.calc;

import com.school.app.business.model.OraclePrices;
import com.school.app.business.model.OracleSize;
import com.school.app.business.model.Settings;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** R5: what an Oracle server costs for some days of a month, from Oracle's price list. */
public final class OracleCostCalculator {

    private OracleCostCalculator() { }

    public static BigDecimal cost(OracleSize s, int activeDays, int daysInMonth, OraclePrices p, Settings set) {
        if (activeDays <= 0 || daysInMonth <= 0) return BigDecimal.ZERO.setScale(2);
        BigDecimal hours = BigDecimal.valueOf(activeDays * 24L);
        BigDecimal freeOcpuHours = s.freeAllowance() ? set.oracleFreeOcpuHours() : BigDecimal.ZERO;
        BigDecimal freeGbHours = s.freeAllowance() ? set.oracleFreeGbHours() : BigDecimal.ZERO;
        BigDecimal freeDisk = s.freeAllowance() ? set.oracleFreeDiskGb() : BigDecimal.ZERO;

        BigDecimal ocpu = positive(s.ocpus().multiply(hours).subtract(freeOcpuHours)).multiply(p.ocpuHour());
        BigDecimal memory = positive(s.memoryGb().multiply(hours).subtract(freeGbHours)).multiply(p.gbHour());
        BigDecimal share = BigDecimal.valueOf(activeDays).divide(BigDecimal.valueOf(daysInMonth), 10, RoundingMode.HALF_UP);
        BigDecimal diskPrice = p.diskGbMonth().add(BigDecimal.valueOf(s.vpu()).multiply(p.perfUnitMonth()));
        BigDecimal disk = positive(s.diskGb().subtract(freeDisk)).multiply(diskPrice).multiply(share);
        return ocpu.add(memory).add(disk).setScale(2, RoundingMode.HALF_UP);
    }

    private static BigDecimal positive(BigDecimal v) {
        return v.signum() < 0 ? BigDecimal.ZERO : v;
    }
}
