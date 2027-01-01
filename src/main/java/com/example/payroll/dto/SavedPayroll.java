package com.example.payroll.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** payrolls テーブルに保存された給与計算結果 */
public record SavedPayroll(
    Long employeeId,
    String employeeName,
    String targetMonth,
    BigDecimal baseHourlyWage,
    BigDecimal grossPay,
    BigDecimal totalDeduction,
    BigDecimal netPay,
    LocalDateTime calculatedAt
) {}
