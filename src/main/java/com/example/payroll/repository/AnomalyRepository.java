package com.example.payroll.repository;

import com.example.payroll.dto.LongWorkday;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.util.List;

/** 異常検知用の参照専用クエリ */
@Repository
public class AnomalyRepository {

    private final JdbcClient jdbcClient;

    public AnomalyRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    /** 対象月で、通常勤務 + 残業 が thresholdMinutes 以上の日を取得 */
    public List<LongWorkday> findLongWorkdays(String targetMonth, int thresholdMinutes) {
        String sql = """
            SELECT
                a.employee_id,
                e.name AS employee_name,
                a.work_date,
                (a.work_minutes + a.overtime_minutes) AS total_minutes
            FROM attendances a
            JOIN employees e ON a.employee_id = e.id
            WHERE TO_CHAR(a.work_date, 'YYYY-MM') = ?
              AND (a.work_minutes + a.overtime_minutes) >= ?
            ORDER BY a.employee_id, a.work_date
            """;

        return jdbcClient.sql(sql)
            .param(targetMonth)
            .param(thresholdMinutes)
            .query(LongWorkday.class)
            .list();
    }
}
