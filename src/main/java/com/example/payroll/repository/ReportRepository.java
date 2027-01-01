package com.example.payroll.repository;

import com.example.payroll.dto.AuditLog;
import com.example.payroll.dto.SavedPayroll;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/** レポート用の参照専用クエリ（SQL は固定。AI には生成させない） */
@Repository
public class ReportRepository {

    private final JdbcClient jdbcClient;

    public ReportRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    /** 給与計算結果が保存されている最新の月 */
    public Optional<String> findLatestPayrollMonth() {
        return jdbcClient.sql("SELECT MAX(target_month) FROM payrolls")
            .query(String.class)
            .optional();
    }

    /** 保存済みの給与計算結果（計算時の時給スナップショットを含む） */
    public Optional<SavedPayroll> findSavedPayroll(Long employeeId, String targetMonth) {
        String sql = """
            SELECT
                p.employee_id,
                e.name AS employee_name,
                p.target_month,
                p.base_hourly_wage,
                p.gross_pay,
                p.total_deduction,
                p.net_pay,
                p.calculated_at
            FROM payrolls p
            JOIN employees e ON p.employee_id = e.id
            WHERE p.employee_id = ? AND p.target_month = ?
            """;

        return jdbcClient.sql(sql)
            .param(employeeId)
            .param(targetMonth)
            .query(SavedPayroll.class)
            .optional();
    }

    /** 指定月（作成日時ベース）の監査ログを古い順に取得 */
    public List<AuditLog> findAuditLogsByMonth(String targetMonth) {
        String sql = """
            SELECT id, action, target_type, target_id, summary, created_at
            FROM audit_logs
            WHERE TO_CHAR(created_at, 'YYYY-MM') = ?
            ORDER BY created_at, id
            """;

        return jdbcClient.sql(sql)
            .param(targetMonth)
            .query(AuditLog.class)
            .list();
    }
}
