package com.example.payroll.controller;

import com.example.payroll.dto.AiQueryRequest;
import com.example.payroll.dto.AiQueryResponse;
import com.example.payroll.dto.AnomalyCheckResponse;
import com.example.payroll.dto.AuditLogSummaryResponse;
import com.example.payroll.dto.PayrollExplanationResponse;
import com.example.payroll.service.AiQueryService;
import com.example.payroll.service.AnomalyDetectionService;
import com.example.payroll.service.AuditLogSummaryService;
import com.example.payroll.service.PayrollExplanationService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/ai")
public class AiController {

    private final AnomalyDetectionService anomalyDetectionService;

    private final AiQueryService aiQueryService;

    private final PayrollExplanationService payrollExplanationService;

    private final AuditLogSummaryService auditLogSummaryService;

    public AiController(
        AnomalyDetectionService anomalyDetectionService,
        AiQueryService aiQueryService,
        PayrollExplanationService payrollExplanationService,
        AuditLogSummaryService auditLogSummaryService
    ) {
        this.anomalyDetectionService = anomalyDetectionService;
        this.aiQueryService = aiQueryService;
        this.payrollExplanationService = payrollExplanationService;
        this.auditLogSummaryService = auditLogSummaryService;
    }

    /**
     * 給与明細の説明
     * GET /api/ai/explain-payroll?month=YYYY-MM&employeeId=123
     */
    @GetMapping("/explain-payroll")
    public ResponseEntity<PayrollExplanationResponse> explainPayroll(
        @RequestParam String month,
        @RequestParam Long employeeId
    ) {
        return ResponseEntity.ok(payrollExplanationService.explain(employeeId, month));
    }

    /**
     * 監査ログの変更履歴要約
     * GET /api/ai/summarize-audit-logs?month=YYYY-MM
     */
    @GetMapping("/summarize-audit-logs")
    public ResponseEntity<AuditLogSummaryResponse> summarizeAuditLogs(@RequestParam String month) {
        return ResponseEntity.ok(auditLogSummaryService.summarize(month));
    }

    /**
     * 確定前チェック（異常検知 + AI 要約）
     * GET /api/ai/anomalies?month=YYYY-MM
     */
    @GetMapping("/anomalies")
    public ResponseEntity<AnomalyCheckResponse> anomalies(@RequestParam String month) {
        return ResponseEntity.ok(anomalyDetectionService.check(month));
    }

    /**
     * 自然言語でのデータ照会
     * POST /api/ai/query  { "month": "YYYY-MM"（任意）, "question": "..." }
     */
    @PostMapping("/query")
    public ResponseEntity<AiQueryResponse> query(@Valid @RequestBody AiQueryRequest request) {
        return ResponseEntity.ok(aiQueryService.query(request));
    }
}
