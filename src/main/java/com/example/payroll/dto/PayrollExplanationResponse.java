package com.example.payroll.dto;

/**
 * 給与明細の説明。
 *
 * @param explanation 説明文（AI 生成、または定型）
 * @param aiGenerated explanation が Gemini で生成されたか
 * @param aiNote      AI を使わなかった理由、保存値との差異などの注意
 * @param detail      Java 側で算出した内訳（根拠）
 * @param saved       保存済みの給与計算結果（根拠）
 */
public record PayrollExplanationResponse(
    String month,
    Long employeeId,
    String employeeName,
    String explanation,
    boolean aiGenerated,
    String aiNote,
    PayrollDetailResponse detail,
    SavedPayroll saved
) {}
