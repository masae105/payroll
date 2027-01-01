package com.example.payroll.dto;

import java.math.BigDecimal;
import java.util.List;

/**
 * AI に渡す／根拠として画面に表示する月次サマリー（Java 側で集計済みの値のみ）。
 *
 * @param payrollCalculated この月の給与計算結果が保存されているか
 */
public record MonthlyReportSummary(
    String month,
    boolean payrollCalculated,
    int employeeCount,
    BigDecimal totalGrossPay,
    BigDecimal totalDeduction,
    BigDecimal totalNetPay,
    List<EmployeeFigures> employees
) {
    /** @param grossPay 給与未計算の場合は null */
    public record EmployeeFigures(
        Long employeeId,
        String name,
        int workMinutes,
        int overtimeMinutes,
        int nightMinutes,
        BigDecimal grossPay
    ) {}
}
