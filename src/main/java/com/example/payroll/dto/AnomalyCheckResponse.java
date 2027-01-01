package com.example.payroll.dto;

import java.util.List;

/**
 * 確定前チェックの結果。
 *
 * @param summary     確認ポイントの要約（AI 生成、または定型文）
 * @param aiGenerated summary が Gemini で生成されたか
 * @param aiNote      AI を使わなかった場合の理由など（画面表示用）
 */
public record AnomalyCheckResponse(
    String month,
    String previousMonth,
    List<AnomalyFinding> findings,
    String summary,
    boolean aiGenerated,
    String aiNote
) {}
