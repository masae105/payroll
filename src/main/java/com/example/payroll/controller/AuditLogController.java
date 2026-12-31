package com.example.payroll.controller;

import com.example.payroll.dto.AuditLog;
import com.example.payroll.service.AuditLogService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/audit-logs")
public class AuditLogController {

    private final AuditLogService auditLogService;

    public AuditLogController(AuditLogService auditLogService) {
        this.auditLogService = auditLogService;
    }

    /**
     * 最新の操作履歴を取得
     * GET /api/audit-logs?limit=50
     */
    @GetMapping
    public List<AuditLog> getAuditLogs(@RequestParam(name = "limit", defaultValue = "50") int limit) {
        return auditLogService.findLatest(limit);
    }
}
