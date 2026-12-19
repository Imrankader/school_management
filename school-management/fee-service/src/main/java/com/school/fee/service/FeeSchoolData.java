package com.school.fee.service;

import com.school.common.module.SchoolDataModule;
import com.school.common.module.SchoolDataRows;
import com.school.fee.repository.FeeRepository;
import com.school.fee.repository.PaymentRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Billing (fee records and payments) for the school-wide "back up, then clear all data" action. */
@Component
@Order(20)
@RequiredArgsConstructor
public class FeeSchoolData implements SchoolDataModule {

    static final String FEES = "Fees";
    static final String PAYMENTS = "Payments";

    private final FeeRepository feeRepository;
    private final PaymentRepository paymentRepository;

    @Override
    public Map<String, Long> countSchoolData(Long schoolId) {
        Map<String, Long> counts = new LinkedHashMap<>();
        counts.put(FEES, feeRepository.countBySchoolId(schoolId));
        counts.put(PAYMENTS, paymentRepository.countBySchoolId(schoolId));
        return counts;
    }

    @Override
    public Map<String, List<Map<String, Object>>> exportSchoolData(Long schoolId) {
        Map<String, List<Map<String, Object>>> data = new LinkedHashMap<>();
        data.put(FEES, SchoolDataRows.toRows(feeRepository.findBySchoolId(schoolId)));
        data.put(PAYMENTS, SchoolDataRows.toRows(paymentRepository.findBySchoolId(schoolId)));
        return data;
    }

    @Override
    @Transactional(transactionManager = "feeTransactionManager")
    public Map<String, Long> clearSchoolData(Long schoolId) {
        Map<String, Long> deleted = new LinkedHashMap<>();
        // payments first: they refer to the fee they were paid against
        deleted.put(PAYMENTS, (long) paymentRepository.deleteAllBySchoolId(schoolId));
        deleted.put(FEES, (long) feeRepository.deleteAllBySchoolId(schoolId));
        return deleted;
    }
}
