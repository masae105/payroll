package com.example.payroll.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record PayrollResult(
    Long employeeId,
    String employeeName,
    String targetMonth,
    BigDecimal grossPay,
    BigDecimal totalDeduction,
    BigDecimal netPay,
    LocalDateTime calculatedAt
) {}
