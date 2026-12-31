package com.example.payroll.service;

import com.example.payroll.dto.AttendanceSummary;
import com.example.payroll.dto.AuditAction;
import com.example.payroll.dto.PayrollDetailResponse;
import com.example.payroll.dto.PayrollResult;
import com.example.payroll.exception.ResourceNotFoundException;
import com.example.payroll.repository.PayrollRepository;
import com.example.payroll.repository.EmployeeRepository;
import com.example.payroll.dto.EmployeeDTO;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;

@Service
public class PayrollService {

    private final PayrollRepository payrollRepository;
    private final EmployeeRepository employeeRepository;

    // 割増率の定数
    private static final BigDecimal OVERTIME_RATE = new BigDecimal("1.25");
    private static final BigDecimal NIGHT_RATE = new BigDecimal("0.25");
    private static final BigDecimal HUNDRED = new BigDecimal("100");
    private static final BigDecimal SIXTY = new BigDecimal("60");

    private final PayrollMonthService payrollMonthService;
    private final AuditLogService auditLogService;

    public PayrollService(
        PayrollRepository payrollRepository,
        EmployeeRepository employeeRepository,
        PayrollMonthService payrollMonthService,
        AuditLogService auditLogService
    ) {
        this.payrollRepository = payrollRepository;
        this.employeeRepository = employeeRepository;
        this.payrollMonthService = payrollMonthService;
        this.auditLogService = auditLogService;
    }

    /**
     * 月次給与を一括計算・保存
     */
    @Transactional
    public List<PayrollResult> calculateMonthlyPayroll(String targetMonth) {
        YearMonth yearMonth = YearMonth.parse(targetMonth);
        LocalDate targetDate = yearMonth.atDay(1);
        payrollMonthService.assertEditable(targetMonth);

        List<AttendanceSummary> attendanceSummaries = payrollRepository.getAttendanceSummary(targetMonth);
        List<PayrollRepository.DeductionRateRecord> deductionRates = payrollRepository.getDeductionRates(targetDate);

        List<PayrollResult> results = new ArrayList<>();
        LocalDateTime calculatedAt = LocalDateTime.now();

        for (AttendanceSummary summary : attendanceSummaries) {
            BigDecimal grossPay = calculateGrossPay(summary);
            BigDecimal totalDeduction = sumDeductions(calculateDeductions(grossPay, deductionRates));
            BigDecimal netPay = grossPay.subtract(totalDeduction);

            payrollRepository.saveOrUpdatePayroll(
                summary.employeeId(),
                targetMonth,
                grossPay,
                totalDeduction,
                netPay,
                calculatedAt,
                summary.baseHourlyWage()
            );

            results.add(new PayrollResult(
                summary.employeeId(),
                summary.name(),
                targetMonth,
                grossPay,
                totalDeduction,
                netPay,
                calculatedAt
            ));
        }

        auditLogService.record(AuditAction.PAYROLL_CALCULATED, targetMonth,
            targetMonth + " の給与を計算（" + results.size() + "名）");
        return results;
    }

    /**
     * 給与計算履歴を取得（再計算なし）
     */
    public List<PayrollResult> getPayrollsByMonth(String targetMonth) {
        // 形式が不正な場合は DateTimeParseException
        YearMonth.parse(targetMonth);
        return payrollRepository.findPayrollsByMonth(targetMonth);
    }

    /**
     * 給与明細の内訳を取得
     */
    public PayrollDetailResponse getPayrollDetail(Long employeeId, String targetMonth) {
        YearMonth yearMonth = YearMonth.parse(targetMonth);
        LocalDate targetDate = yearMonth.atDay(1);

        // 従業員情報を取得
        EmployeeDTO employee = employeeRepository.findById(employeeId);
        if (employee == null) {
            throw new ResourceNotFoundException("従業員が見つかりません: " + employeeId);
        }

        // 勤怠データを取得
        AttendanceSummary attendance = payrollRepository.getAttendanceSummaryForEmployee(employeeId, targetMonth);
        if (attendance == null) {
            throw new ResourceNotFoundException("勤怠データが見つかりません: " + employeeId);
        }

        // 確定済みの月は、後から時給が変更されても計算時点の時給を使う
        BigDecimal hourlyWage = employee.baseHourlyWage();
        if (payrollMonthService.isConfirmed(targetMonth)) {
            hourlyWage = payrollRepository.findSavedHourlyWage(employeeId, targetMonth).orElse(hourlyWage);
        }

        // 給与を計算
        BigDecimal basePay = calculateBasePay(hourlyWage, attendance.totalWorkMinutes());
        BigDecimal overtimePay = calculateOvertimePay(hourlyWage, attendance.totalOvertimeMinutes());
        BigDecimal nightPay = calculateNightPay(hourlyWage, attendance.totalNightMinutes());
        BigDecimal grossPay = calculateGrossPay(new AttendanceSummary(
            employeeId, employee.name(), hourlyWage,
            attendance.totalWorkMinutes(), attendance.totalOvertimeMinutes(), attendance.totalNightMinutes()));

        // 控除を計算
        List<PayrollDetailResponse.DeductionDetail> deductions =
            calculateDeductions(grossPay, payrollRepository.getDeductionRates(targetDate));
        BigDecimal totalDeduction = sumDeductions(deductions);
        BigDecimal netPay = grossPay.subtract(totalDeduction);

        return new PayrollDetailResponse(
            employeeId,
            employee.name(),
            targetMonth,
            hourlyWage,
            attendance.totalWorkMinutes(),
            attendance.totalOvertimeMinutes(),
            attendance.totalNightMinutes(),
            basePay.setScale(0, RoundingMode.DOWN),
            overtimePay.setScale(0, RoundingMode.DOWN),
            nightPay.setScale(0, RoundingMode.DOWN),
            grossPay,
            deductions,
            totalDeduction,
            netPay
        );
    }

    /**
     * 基本給を計算
     */
    private BigDecimal calculateBasePay(BigDecimal baseWage, int workMinutes) {
        return baseWage
            .multiply(BigDecimal.valueOf(workMinutes))
            .divide(SIXTY, 2, RoundingMode.DOWN);
    }

    /**
     * 残業手当を計算
     */
    private BigDecimal calculateOvertimePay(BigDecimal baseWage, int overtimeMinutes) {
        return baseWage
            .multiply(OVERTIME_RATE)
            .multiply(BigDecimal.valueOf(overtimeMinutes))
            .divide(SIXTY, 2, RoundingMode.DOWN);
    }

    /**
     * 深夜手当を計算
     */
    private BigDecimal calculateNightPay(BigDecimal baseWage, int nightMinutes) {
        return baseWage
            .multiply(NIGHT_RATE)
            .multiply(BigDecimal.valueOf(nightMinutes))
            .divide(SIXTY, 2, RoundingMode.DOWN);
    }

    /**
     * 総支給額を計算（1円未満切り捨て）
     * 端数の誤差を防ぐため、分 × 割増率をすべて合計してから最後に60で割る
     */
    private BigDecimal calculateGrossPay(AttendanceSummary summary) {
        BigDecimal weightedMinutes = BigDecimal.valueOf(summary.totalWorkMinutes())
            .add(OVERTIME_RATE.multiply(BigDecimal.valueOf(summary.totalOvertimeMinutes())))
            .add(NIGHT_RATE.multiply(BigDecimal.valueOf(summary.totalNightMinutes())));

        return summary.baseHourlyWage()
            .multiply(weightedMinutes)
            .divide(SIXTY, 0, RoundingMode.DOWN);
    }

    /**
     * 控除項目ごとの控除額を計算（項目ごとに1円未満切り捨て）
     */
    private List<PayrollDetailResponse.DeductionDetail> calculateDeductions(
        BigDecimal grossPay,
        List<PayrollRepository.DeductionRateRecord> rates
    ) {
        return rates.stream()
            .map(rate -> new PayrollDetailResponse.DeductionDetail(
                rate.itemName(),
                rate.rate(),
                grossPay.multiply(rate.rate()).divide(HUNDRED, 0, RoundingMode.DOWN)))
            .toList();
    }

    private BigDecimal sumDeductions(List<PayrollDetailResponse.DeductionDetail> deductions) {
        return deductions.stream()
            .map(PayrollDetailResponse.DeductionDetail::amount)
            .reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
