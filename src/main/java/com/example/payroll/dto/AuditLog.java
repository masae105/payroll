package com.example.payroll.dto;

import java.time.LocalDateTime;

public record AuditLog(
    Long id,
    String action,
    String targetType,
    String targetId,
    String summary,
    LocalDateTime createdAt
) {}
