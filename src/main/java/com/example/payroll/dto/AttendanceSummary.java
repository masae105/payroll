package com.example.payroll.dto;

import java.math.BigDecimal;

public record AttendanceSummary(
    Long employeeId,
    String name,
    BigDecimal baseHourlyWage,
    int totalWorkMinutes,
    int totalOvertimeMinutes,
    int totalNightMinutes
) {}