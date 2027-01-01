package com.example.payroll.dto;

import java.time.LocalDate;

/** 1日の労働時間（通常 + 残業）が閾値以上の日 */
public record LongWorkday(
    Long employeeId,
    String employeeName,
    LocalDate workDate,
    int totalMinutes
) {}
