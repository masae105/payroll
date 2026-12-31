package com.example.payroll.dto;

import java.time.LocalDate;

public record AttendanceRecord(
    Long id,
    Long employeeId,
    String employeeName,
    LocalDate workDate,
    int workMinutes,
    int overtimeMinutes,
    int nightMinutes
) {}
