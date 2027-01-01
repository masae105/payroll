package com.example.payroll.dto;

/**
 * 自然言語照会の回答。
 *
 * @param answer      回答（AI 生成、または定型フォーマット）
 * @param aiGenerated answer が Gemini で生成されたか
 * @param aiNote      AI を使わなかった理由など
 * @param current     根拠データ（対象月）
 * @param previous    根拠データ（前月）
 */
public record AiQueryResponse(
    String month,
    String previousMonth,
    String question,
    String answer,
    boolean aiGenerated,
    String aiNote,
    MonthlyReportSummary current,
    MonthlyReportSummary previous
) {}
