package com.example.payroll.repository;

import com.example.payroll.dto.AttendanceSummary;
import com.example.payroll.dto.PayrollResult;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public class PayrollRepository {

    private final JdbcClient jdbcClient;

    public PayrollRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    /**
     * 対象月の従業員ごとの勤怠集計を取得
     */
    public List<AttendanceSummary> getAttendanceSummary(String targetMonth) {
        String sql = """
            SELECT
                e.id AS employee_id,
                e.name,
                e.base_hourly_wage,
                COALESCE(SUM(a.work_minutes), 0) as total_work_minutes,
                COALESCE(SUM(a.overtime_minutes), 0) as total_overtime_minutes,
                COALESCE(SUM(a.night_minutes), 0) as total_night_minutes
            FROM employees e
            LEFT JOIN attendances a ON e.id = a.employee_id
                AND TO_CHAR(a.work_date, 'YYYY-MM') = ?
            GROUP BY e.id, e.name, e.base_hourly_wage
            ORDER BY e.id
            """;

        return jdbcClient.sql(sql)
            .param(targetMonth)
            .query(AttendanceSummary.class)
            .list();
    }

    /**
     * 給与情報をUPSERT（ON CONFLICT で更新）
     */
    public void saveOrUpdatePayroll(
        Long employeeId,
        String targetMonth,
        BigDecimal grossPay,
        BigDecimal totalDeduction,
        BigDecimal netPay,
        LocalDateTime calculatedAt,
        BigDecimal baseHourlyWage
    ) {
        String sql = """
            INSERT INTO payrolls (employee_id, target_month, gross_pay, total_deduction, net_pay, calculated_at, base_hourly_wage)
            VALUES (?, ?, ?, ?, ?, ?, ?)
            ON CONFLICT (employee_id, target_month)
            DO UPDATE SET
                gross_pay = EXCLUDED.gross_pay,
                total_deduction = EXCLUDED.total_deduction,
                net_pay = EXCLUDED.net_pay,
                calculated_at = EXCLUDED.calculated_at,
                base_hourly_wage = EXCLUDED.base_hourly_wage
            """;

        jdbcClient.sql(sql)
            .param(employeeId)
            .param(targetMonth)
            .param(grossPay)
            .param(totalDeduction)
            .param(netPay)
            .param(calculatedAt)
            .param(baseHourlyWage)
            .update();
    }

    /**
     * 給与計算時に保存した時給を取得
     */
    public Optional<BigDecimal> findSavedHourlyWage(Long employeeId, String targetMonth) {
        String sql = """
            SELECT base_hourly_wage
            FROM payrolls
            WHERE employee_id = ? AND target_month = ?
            """;

        return jdbcClient.sql(sql)
            .param(employeeId)
            .param(targetMonth)
            .query(BigDecimal.class)
            .optional();
    }

    /**
     * 対象月の給与を取得（従業員名付き）
     */
    public List<PayrollResult> findPayrollsByMonth(String targetMonth) {
        String sql = """
            SELECT
                p.employee_id,
                e.name AS employee_name,
                p.target_month,
                p.gross_pay,
                p.total_deduction,
                p.net_pay,
                p.calculated_at
            FROM payrolls p
            JOIN employees e ON p.employee_id = e.id
            WHERE p.target_month = ?
            ORDER BY p.employee_id
            """;

        return jdbcClient.sql(sql)
            .param(targetMonth)
            .query(PayrollResult.class)
            .list();
    }

    /**
     * 対象月の従業員ごとの勤怠データを取得
     */
    public AttendanceSummary getAttendanceSummaryForEmployee(Long employeeId, String targetMonth) {
        String sql = """
            SELECT
                e.id AS employee_id,
                e.name,
                e.base_hourly_wage,















                COALESCE(SUM(a.work_minutes), 0) as total_work_minutes,
                COALESCE(SUM(a.overtime_minutes), 0) as total_overtime_minutes,
                COALESCE(SUM(a.night_minutes), 0) as total_night_minutes
            FROM employees e
            LEFT JOIN attendances a ON e.id = a.employee_id
                AND TO_CHAR(a.work_date, 'YYYY-MM') = ?
            WHERE e.id = ?
            GROUP BY e.id, e.name, e.base_hourly_wage
            """;

        return jdbcClient.sql(sql)
            .param(targetMonth)
            .param(employeeId)
            .query(AttendanceSummary.class)
            .optional()
            .orElse(null);
    }

    /**
     * 有効な控除率一覧を対象日付で取得
     */
    public List<DeductionRateRecord> getDeductionRates(LocalDate targetDate) {
        String sql = """
            SELECT item_name, rate
            FROM deduction_rates
            WHERE effective_from <= ?
            AND (effective_to IS NULL OR effective_to >= ?)
            ORDER BY item_name
            """;

        return jdbcClient.sql(sql)
            .param(targetDate)
            .param(targetDate)
            .query(DeductionRateRecord.class)
            .list();
    }

    /**
     * 勤怠データをUPSERT
     */
    public void upsertAttendance(
        Long employeeId,
        LocalDate workDate,
        int workMinutes,
        int overtimeMinutes,
        int nightMinutes
    ) {
        String sql = """
            INSERT INTO attendances (employee_id, work_date, work_minutes, overtime_minutes, night_minutes)
            VALUES (?, ?, ?, ?, ?)
            ON CONFLICT (employee_id, work_date)
            DO UPDATE SET
                work_minutes = EXCLUDED.work_minutes,
                overtime_minutes = EXCLUDED.overtime_minutes,
                night_minutes = EXCLUDED.night_minutes
            """;

        jdbcClient.sql(sql)
            .param(employeeId)
            .param(workDate)
            .param(workMinutes)
            .param(overtimeMinutes)
            .param(nightMinutes)
            .update();
    }

    /**
     * 控除率レコード
     */
    public record DeductionRateRecord(String itemName, BigDecimal rate) {}
}
