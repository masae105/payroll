package com.example.payroll.dto;

public record EmployeeDTO(
    Long id,
    String name,
    java.math.BigDecimal baseHourlyWage
) {}
