package com.example.payroll;

import com.example.payroll.dto.PayrollResult;
import com.example.payroll.dto.PayrollStatus;
import com.example.payroll.repository.AuditLogRepository;
import com.example.payroll.repository.EmployeeRepository;
import com.example.payroll.repository.PayrollMonthRepository;
import com.example.payroll.repository.PayrollRepository;
import com.example.payroll.service.AuditLogService;
import com.example.payroll.service.PayrollMonthService;
import com.example.payroll.service.PayrollService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PayrollMonthServiceTest {

    private static final String MONTH = "2026-12";

    @Mock
    private PayrollMonthRepository payrollMonthRepository;

    @Mock
    private PayrollRepository payrollRepository;

    @Mock
    private EmployeeRepository employeeRepository;

    @Mock
    private AuditLogRepository auditLogRepository;

    private AuditLogService auditLogService;

    private PayrollMonthService payrollMonthService;

    @BeforeEach
    void setUp() {
        auditLogService = new AuditLogService(auditLogRepository);
        payrollMonthService =
            new PayrollMonthService(payrollMonthRepository, payrollRepository, auditLogService);
    }

    @Test
    void unregisteredMonthIsDraft() {
        assertEquals(PayrollStatus.DRAFT, payrollMonthService.getStatus(MONTH).status());
    }

    @Test
    void confirmMarksMonthWithResults() {
        when(payrollMonthRepository.lockAndGetStatus(MONTH)).thenReturn(PayrollStatus.DRAFT);
        when(payrollRepository.findPayrollsByMonth(MONTH)).thenReturn(List.of(new PayrollResult(
            1L, "山田 太郎", MONTH, BigDecimal.ONE, BigDecimal.ZERO, BigDecimal.ONE, LocalDateTime.now())));

        assertEquals(PayrollStatus.CONFIRMED, payrollMonthService.confirm(MONTH).status());
        verify(payrollMonthRepository).markConfirmed(eq(MONTH), any());
        verify(auditLogRepository).insert("PAYROLL_CONFIRMED", "PAYROLL", MONTH, "2026-12 の給与を確定");
    }

    @Test
    void confirmRejectsMonthWithoutResults() {
        when(payrollRepository.findPayrollsByMonth(MONTH)).thenReturn(List.of());

        assertThrows(IllegalStateException.class, () -> payrollMonthService.confirm(MONTH));
        verify(payrollMonthRepository, never()).markConfirmed(any(), any());
        verifyNoInteractions(auditLogRepository);
    }

    @Test
    void recalculationIsBlockedForConfirmedMonth() {
        when(payrollMonthRepository.lockAndGetStatus(MONTH)).thenReturn(PayrollStatus.CONFIRMED);
        PayrollService payrollService =
            new PayrollService(payrollRepository, employeeRepository, payrollMonthService, auditLogService);

        assertThrows(IllegalStateException.class, () -> payrollService.calculateMonthlyPayroll(MONTH));
        verifyNoInteractions(payrollRepository, auditLogRepository);
    }
}
