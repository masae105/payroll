package com.example.payroll.dto;

import java.util.Map;

/**
 * 監査ログの変更履歴要約。
 *
 * @param countsByAction 操作種別ごとの件数（例：EMPLOYEE_UPDATED → 2）
 * @param summary        要約（AI 生成、または定型）
 */
public record AuditLogSummaryResponse(
    String month,
    int totalCount,
    Map<String, Long> countsByAction,
    String summary,
    boolean aiGenerated,
    String aiNote
) {}
