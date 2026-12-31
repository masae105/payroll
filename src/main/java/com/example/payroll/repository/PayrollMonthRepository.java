package com.example.payroll.repository;

import com.example.payroll.dto.PayrollStatus;
import com.example.payroll.dto.PayrollStatusResponse;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.Optional;

@Repository
public class PayrollMonthRepository {

    private final JdbcClient jdbcClient;

    public PayrollMonthRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    public Optional<PayrollStatusResponse> findByMonth(String month) {
        return jdbcClient.sql("SELECT month, status, confirmed_at FROM payroll_months WHERE month = ?")
            .param(month)
            .query((rs, rowNum) -> new PayrollStatusResponse(
                rs.getString("month"),
                PayrollStatus.valueOf(rs.getString("status")),
                rs.getObject("confirmed_at", LocalDateTime.class)))
            .optional();
    }

    /**
     * 対象月の行をトランザクション終了までロックしてステータスを返す（未登録なら DRAFT で作成）
     */
    public PayrollStatus lockAndGetStatus(String month) {
        jdbcClient.sql("INSERT INTO payroll_months (month) VALUES (?) ON CONFLICT (month) DO NOTHING")
            .param(month)
            .update();

        String status = jdbcClient.sql("SELECT status FROM payroll_months WHERE month = ? FOR UPDATE")
            .param(month)
            .query(String.class)
            .single();
        return PayrollStatus.valueOf(status);
    }

    public void markConfirmed(String month, LocalDateTime confirmedAt) {
        jdbcClient.sql("UPDATE payroll_months SET status = ?, confirmed_at = ? WHERE month = ?")
            .param(PayrollStatus.CONFIRMED.name())
            .param(confirmedAt)
            .param(month)
            .update();
    }
}
