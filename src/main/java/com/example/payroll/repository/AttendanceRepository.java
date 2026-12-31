package com.example.payroll.repository;

import com.example.payroll.dto.AttendanceRecord;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@Repository
public class AttendanceRepository {

    private final JdbcClient jdbcClient;

    public AttendanceRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    /**
     * 指定月の勤怠一覧を日付順で取得（employeeId が null の場合は全従業員）
     */
    public List<AttendanceRecord> findByMonth(String targetMonth, Long employeeId) {
        String sql = """
            SELECT
                a.id,
                a.employee_id,
                e.name AS employee_name,
                a.work_date,
                a.work_minutes,
                a.overtime_minutes,
                a.night_minutes
            FROM attendances a
            JOIN employees e ON a.employee_id = e.id
            WHERE TO_CHAR(a.work_date, 'YYYY-MM') = :month
            """
            + (employeeId != null ? "AND a.employee_id = :employeeId\n" : "")
            + "ORDER BY a.work_date, a.employee_id";

        var statement = jdbcClient.sql(sql).param("month", targetMonth);
        if (employeeId != null) {
            statement = statement.param("employeeId", employeeId);
        }
        return statement.query(AttendanceRecord.class).list();
    }

    public Optional<AttendanceRecord> findById(Long id) {
        String sql = """
            SELECT
                a.id,
                a.employee_id,
                e.name AS employee_name,
                a.work_date,
                a.work_minutes,
                a.overtime_minutes,
                a.night_minutes
            FROM attendances a
            JOIN employees e ON a.employee_id = e.id
            WHERE a.id = ?
            """;

        return jdbcClient.sql(sql)
            .param(id)
            .query(AttendanceRecord.class)
            .optional();
    }

    /**
     * 勤怠データを削除し、削除した件数を返す
     */
    public int deleteById(Long id) {
        return jdbcClient.sql("DELETE FROM attendances WHERE id = ?")
            .param(id)
            .update();
    }

    /**
     * 勤怠データをUPSERTし、対象行の id を返す
     */
    public long upsertAttendance(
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
            RETURNING id
            """;

        return jdbcClient.sql(sql)
            .param(employeeId)
            .param(workDate)
            .param(workMinutes)
            .param(overtimeMinutes)
            .param(nightMinutes)
            .query(Long.class)
            .single();
    }
}
