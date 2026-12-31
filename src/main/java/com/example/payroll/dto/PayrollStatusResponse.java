package com.example.payroll.dto;

import java.time.LocalDateTime;

public record PayrollStatusResponse(
    String month,
    PayrollStatus status,
    LocalDateTime confirmedAt
) {}
