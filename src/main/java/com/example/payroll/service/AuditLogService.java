package com.example.payroll.service;

import com.example.payroll.dto.AuditAction;
import com.example.payroll.dto.AuditLog;
import com.example.payroll.repository.AuditLogRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class AuditLogService {

    private static final int MAX_LIMIT = 500;

    private final AuditLogRepository auditLogRepository;

    public AuditLogService(AuditLogRepository auditLogRepository) {
        this.auditLogRepository = auditLogRepository;
    }

    /**
     * 操作を記録する。操作本体と一緒にコミット／ロールバックされるよう、
     * 呼び出し元のトランザクション内で実行する。
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void record(AuditAction action, Object targetId, String summary) {
        auditLogRepository.insert(action.name(), action.targetType(), String.valueOf(targetId), summary);
    }

    public List<AuditLog> findLatest(int limit) {
        if (limit < 1) {
            throw new IllegalArgumentException("limit は1以上を指定してください。");
        }
        return auditLogRepository.findLatest(Math.min(limit, MAX_LIMIT));
    }
}
