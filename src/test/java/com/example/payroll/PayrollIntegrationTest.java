package com.example.payroll;

import com.example.payroll.dto.AttendanceRequest;
import com.example.payroll.dto.PayrollDetailResponse;
import com.example.payroll.dto.PayrollResult;
import com.example.payroll.dto.PayrollStatus;
import com.example.payroll.service.AttendanceService;
import com.example.payroll.service.PayrollMonthService;
import com.example.payroll.service.PayrollService;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Testcontainers の PostgreSQL を使った結合テスト。
 * Docker が使えない環境では自動的にスキップされる。
 * <p>
 * 月次確定は取り消せないため、テストは @Order の順に実行し、確定は最後に行う。
 */
@SpringBootTest(properties = "gemini.enabled=false") // 外部 API を呼ばない
@Testcontainers(disabledWithoutDocker = true)
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class PayrollIntegrationTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:16-alpine");

    @Autowired
    private JdbcClient jdbcClient;

    @Autowired
    private PayrollService payrollService;

    @Autowired
    private PayrollMonthService payrollMonthService;

    @Autowired
    private AttendanceService attendanceService;

    private long count(String sql) {
        return jdbcClient.sql(sql).query(Long.class).single();
    }

    @Test
    @Order(1)
    void loadsSchemaAndSampleData() {
        assertEquals(2, count("SELECT COUNT(*) FROM employees"));
        assertEquals(20, count("SELECT COUNT(*) FROM attendances"));
        assertEquals(10, count("SELECT COUNT(*) FROM attendances WHERE TO_CHAR(work_date, 'YYYY-MM') = '2026-11'"));
        assertEquals(10, count("SELECT COUNT(*) FROM attendances WHERE TO_CHAR(work_date, 'YYYY-MM') = '2026-12'"));
        assertEquals(4, count("SELECT COUNT(*) FROM deduction_rates"));
        assertEquals(0, count("SELECT COUNT(*) FROM payrolls"));
    }

    @Test
    @Order(2)
    void calculatesAndSavesPayrollFor2026_12() {
        List<PayrollResult> results = payrollService.calculateMonthlyPayroll("2026-12");

        assertEquals(2, results.size());
        assertEquals(2, count("SELECT COUNT(*) FROM payrolls WHERE target_month = '2026-12'"));

        // 山田：時給1,500円 × (2,340 + 1.25×150 + 0.25×30)分 ÷ 60 = 63,375円
        assertSaved(1L, new BigDecimal("63375"), new BigDecimal("1500"));
        // 佐藤：時給1,800円 × (2,340 + 1.25×150 + 0.25×90)分 ÷ 60 = 76,500円
        assertSaved(2L, new BigDecimal("76500"), new BigDecimal("1800"));

        // 保存値と明細（控除内訳）が一致する
        for (PayrollResult r : results) {
            PayrollDetailResponse detail = payrollService.getPayrollDetail(r.employeeId(), "2026-12");
            assertEquals(0, detail.grossPay().compareTo(r.grossPay()));
            assertEquals(0, detail.totalDeduction().compareTo(r.totalDeduction()));
            assertEquals(0, detail.netPay().compareTo(r.netPay()));
            assertEquals(0, r.grossPay().subtract(r.totalDeduction()).compareTo(r.netPay()));
        }
        // 山田の控除：4.5%=2,851 + 9.0%=5,703 + 0.6%=380 + 2.5%=1,584（各項目で切り捨て）
        assertEquals(0, new BigDecimal("10518").compareTo(payrollService.getPayrollDetail(1L, "2026-12").totalDeduction()));

        assertEquals(1, count("SELECT COUNT(*) FROM audit_logs WHERE action = 'PAYROLL_CALCULATED'"));
    }

    private void assertSaved(Long employeeId, BigDecimal gross, BigDecimal wage) {
        record Row(BigDecimal grossPay, BigDecimal baseHourlyWage) {}
        Row row = jdbcClient.sql("SELECT gross_pay, base_hourly_wage FROM payrolls WHERE employee_id = ? AND target_month = '2026-12'")
            .param(employeeId)
            .query(Row.class)
            .single();
        assertEquals(0, gross.compareTo(row.grossPay()));
        assertEquals(0, wage.compareTo(row.baseHourlyWage()));
    }

    @Test
    @Order(3)
    void confirmedMonthRejectsRecalculationAndAttendanceChanges() {
        assertEquals(PayrollStatus.CONFIRMED, payrollMonthService.confirm("2026-12").status());

        assertThrows(IllegalStateException.class, () -> payrollService.calculateMonthlyPayroll("2026-12"));
        assertThrows(IllegalStateException.class, () -> attendanceService.registerAttendance(
            new AttendanceRequest(1L, LocalDate.of(2026, 12, 10), 480, 0, 0)));
        Long existingId = jdbcClient.sql("SELECT id FROM attendances WHERE employee_id = 1 AND work_date = '2026-12-01'")
            .query(Long.class).single();
        assertThrows(IllegalStateException.class, () -> attendanceService.deleteAttendance(existingId));

        // 拒否された操作はデータにもログにも残らない
        assertEquals(10, count("SELECT COUNT(*) FROM attendances WHERE TO_CHAR(work_date, 'YYYY-MM') = '2026-12'"));
        assertEquals(1, count("SELECT COUNT(*) FROM audit_logs WHERE action = 'PAYROLL_CALCULATED'"));
        assertEquals(1, count("SELECT COUNT(*) FROM audit_logs WHERE action = 'PAYROLL_CONFIRMED'"));

        // 未確定の月（2026-11）は引き続き編集できる
        attendanceService.registerAttendance(new AttendanceRequest(1L, LocalDate.of(2026, 11, 9), 480, 0, 0));
        assertEquals(11, count("SELECT COUNT(*) FROM attendances WHERE TO_CHAR(work_date, 'YYYY-MM') = '2026-11'"));
    }
}
