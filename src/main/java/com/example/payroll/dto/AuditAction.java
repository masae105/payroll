package com.example.payroll.dto;

/**
 * 監査ログの操作種別と、その対象の種類
 */
public enum AuditAction {
    EMPLOYEE_CREATED("EMPLOYEE"),
    EMPLOYEE_UPDATED("EMPLOYEE"),
    ATTENDANCE_SAVED("ATTENDANCE"),
    ATTENDANCE_DELETED("ATTENDANCE"),
    PAYROLL_CALCULATED("PAYROLL"),
    PAYROLL_CONFIRMED("PAYROLL");

    private final String targetType;

    AuditAction(String targetType) {
        this.targetType = targetType;
    }

    public String targetType() {
        return targetType;
    }
}
