package com.example.payroll.dto;

/**
 * ルールベースで抽出した異常候補。
 *
 * @param type     OVERTIME_SURGE / OVERTIME_OVER_45H / NIGHT_SURGE / NIGHT_CONCENTRATION / LONG_WORKDAY
 * @param severity HIGH / MEDIUM
 */
public record AnomalyFinding(
    Long employeeId,
    String employeeName,
    String type,
    String severity,
    String message
) {}
