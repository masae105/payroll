package com.example.payroll.repository;

import com.example.payroll.dto.AuditLog;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public class AuditLogRepository {

    private final JdbcClient jdbcClient;

    public AuditLogRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    public void insert(String action, String targetType, String targetId, String summary) {
        String sql = """
            INSERT INTO audit_logs (action, target_type, target_id, summary)
            VALUES (?, ?, ?, ?)
            """;

        jdbcClient.sql(sql)
            .param(action)
            .param(targetType)
            .param(targetId)
            .param(summary)
            .update();
    }

    public List<AuditLog> findLatest(int limit) {
        String sql = """
            SELECT id, action, target_type, target_id, summary, created_at
            FROM audit_logs
            ORDER BY created_at DESC, id DESC
            LIMIT ?
            """;

        return jdbcClient.sql(sql)
            .param(limit)
            .query(AuditLog.class)
            .list();
    }
}
