package com.example.payroll.dto;

import java.math.BigDecimal;
import java.util.List;

public record PayrollDetailResponse(
    Long employeeId,
    String employeeName,
    String targetMonth,
    BigDecimal baseHourlyWage,
    int totalWorkMinutes,
    int totalOvertimeMinutes,
    int totalNightMinutes,
    BigDecimal basePay,
    BigDecimal overtimePay,
    BigDecimal nightPay,
    BigDecimal grossPay,
    List<DeductionDetail> deductions,
    BigDecimal totalDeduction,
    BigDecimal netPay
) {
    public record DeductionDetail(
        String itemName,
        BigDecimal rate,
        BigDecimal amount
    ) {}
}
