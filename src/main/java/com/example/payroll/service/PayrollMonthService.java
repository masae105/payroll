package com.example.payroll.service;

import com.example.payroll.dto.AuditAction;
import com.example.payroll.dto.PayrollStatus;
import com.example.payroll.dto.PayrollStatusResponse;
import com.example.payroll.repository.PayrollMonthRepository;
import com.example.payroll.repository.PayrollRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.YearMonth;

@Service
public class PayrollMonthService {

    private final PayrollMonthRepository payrollMonthRepository;
    private final PayrollRepository payrollRepository;

    private final AuditLogService auditLogService;

    public PayrollMonthService(
        PayrollMonthRepository payrollMonthRepository,
        PayrollRepository payrollRepository,
        AuditLogService auditLogService
    ) {
        this.payrollMonthRepository = payrollMonthRepository;
        this.payrollRepository = payrollRepository;
        this.auditLogService = auditLogService;
    }

    /**
     * 対象月のステータスを取得（未登録の月は DRAFT）
     */
    public PayrollStatusResponse getStatus(String targetMonth) {
        YearMonth.parse(targetMonth);
        return payrollMonthRepository.findByMonth(targetMonth)
            .orElseGet(() -> new PayrollStatusResponse(targetMonth, PayrollStatus.DRAFT, null));
    }

    public boolean isConfirmed(String targetMonth) {
        return getStatus(targetMonth).status() == PayrollStatus.CONFIRMED;
    }

    /**
     * 対象月を確定する
     */
    @Transactional
    public PayrollStatusResponse confirm(String targetMonth) {
        YearMonth.parse(targetMonth);
        assertEditable(targetMonth);

        if (payrollRepository.findPayrollsByMonth(targetMonth).isEmpty()) {
            throw new IllegalStateException(
                targetMonth + " の給与計算結果がありません。給与計算を実行してから確定してください。");
        }

        LocalDateTime confirmedAt = LocalDateTime.now();
        payrollMonthRepository.markConfirmed(targetMonth, confirmedAt);
        auditLogService.record(AuditAction.PAYROLL_CONFIRMED, targetMonth, targetMonth + " の給与を確定");
        return new PayrollStatusResponse(targetMonth, PayrollStatus.CONFIRMED, confirmedAt);
    }

    /**
     * 確定済みの月なら IllegalStateException。
     * 行ロックを保持するため、呼び出し元のトランザクション内で実行する。
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void assertEditable(String targetMonth) {
        if (payrollMonthRepository.lockAndGetStatus(targetMonth) == PayrollStatus.CONFIRMED) {
            throw new IllegalStateException(targetMonth + " は確定済みのため変更できません。");
        }
    }
}
