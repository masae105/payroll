package com.example.payroll;

import com.example.payroll.dto.AttendanceSummary;
import com.example.payroll.dto.AuditAction;
import com.example.payroll.dto.EmployeeDTO;
import com.example.payroll.dto.PayrollDetailResponse;
import com.example.payroll.dto.PayrollResult;
import com.example.payroll.repository.EmployeeRepository;
import com.example.payroll.repository.PayrollRepository;
import com.example.payroll.service.AuditLogService;
import com.example.payroll.service.PayrollMonthService;
import com.example.payroll.service.PayrollService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PayrollServiceTest {

    private static final String MONTH = "2026-12";

    @Mock
    private PayrollRepository payrollRepository;

    @Mock
    private EmployeeRepository employeeRepository;

    @Mock
    private PayrollMonthService payrollMonthService;

    @Mock
    private AuditLogService auditLogService;

    @InjectMocks
    private PayrollService payrollService;

    @Test
    void calculatesSampleEmployeeWithPerItemTruncatedDeductions() {
        PayrollDetailResponse detail = assertPayroll("1500.00", 2340, 150, 30, "63375", "10518", "52857");

        assertEquals(
            List.of(new BigDecimal("2851"), new BigDecimal("5703"), new BigDecimal("380"), new BigDecimal("1584")),
            detail.deductions().stream().map(PayrollDetailResponse.DeductionDetail::amount).toList());
        verify(auditLogService).record(AuditAction.PAYROLL_CALCULATED, MONTH, "2026-12 の給与を計算（1名）");
    }

    @Test
    void returnsZeroForEmployeeWithoutAttendance() {
        assertPayroll("1500.00", 0, 0, 0, "0", "0", "0");
    }

    // 分単位の手当が割り切れない組み合わせ
    @ParameterizedTest(name = "時給{0} 通常{1}分 残業{2}分 深夜{3}分")
    @CsvSource({
        "1003,   7, 7, 7, 292, 47, 245",
        "999.99, 1, 1, 1,  41,  5,  36",
        "1501,   0, 1, 0,  31,  3,  28",
        "1501,   0, 0, 1,   6,  0,   6",
        // 手当ごとに先に切り捨てると 8749 円になる境界ケース
        "1000, 500, 0, 100, 8750, 1450, 7300"
    })
    void truncatesFractionsDown(
        String wage, int work, int overtime, int night,
        String gross, String deduction, String net
    ) {
        assertPayroll(wage, work, overtime, night, gross, deduction, net);
    }

    @Test
    void truncatesOvertimeAndNightPayDown() {
        PayrollDetailResponse detail = assertPayroll("1003", 7, 7, 7, "292", "47", "245");

        assertEquals(new BigDecimal("117"), detail.basePay());      // 117.01...
        assertEquals(new BigDecimal("146"), detail.overtimePay());  // 146.27... (1.25倍)
        assertEquals(new BigDecimal("29"), detail.nightPay());      // 29.25... (0.25倍)
    }

    /**
     * 一覧用・明細用の両方を計算し、金額が期待値と一致することを確認する
     */
    private PayrollDetailResponse assertPayroll(
        String hourlyWage, int work, int overtime, int night,
        String gross, String deduction, String net
    ) {
        BigDecimal wage = new BigDecimal(hourlyWage);
        AttendanceSummary summary = new AttendanceSummary(1L, "山田 太郎", wage, work, overtime, night);
        when(payrollRepository.getAttendanceSummary(MONTH)).thenReturn(List.of(summary));
        when(payrollRepository.getAttendanceSummaryForEmployee(1L, MONTH)).thenReturn(summary);
        when(employeeRepository.findById(1L)).thenReturn(new EmployeeDTO(1L, "山田 太郎", wage));
        when(payrollRepository.getDeductionRates(LocalDate.of(2026, 12, 1))).thenReturn(List.of(
            rate("健康保険", "4.5"), rate("厚生年金", "9.0"), rate("雇用保険", "0.6"), rate("所得税", "2.5")));

        PayrollResult list = payrollService.calculateMonthlyPayroll(MONTH).get(0);
        PayrollDetailResponse detail = payrollService.getPayrollDetail(1L, MONTH);

        BigDecimal expectedGross = new BigDecimal(gross);
        BigDecimal expectedDeduction = new BigDecimal(deduction);
        BigDecimal expectedNet = new BigDecimal(net);

        assertEquals(expectedGross, list.grossPay());
        assertEquals(expectedDeduction, list.totalDeduction());
        assertEquals(expectedNet, list.netPay());
        assertEquals(expectedGross, detail.grossPay());
        assertEquals(expectedDeduction, detail.totalDeduction());
        assertEquals(expectedNet, detail.netPay());
        assertEquals(list.grossPay().subtract(list.totalDeduction()), list.netPay());

        verify(payrollRepository).saveOrUpdatePayroll(
            eq(1L), eq(MONTH), eq(expectedGross), eq(expectedDeduction), eq(expectedNet), any(), eq(wage));
        return detail;
    }

    @Test
    void confirmedMonthDetailKeepsTheWageUsedAtCalculation() {
        // 計算時の時給は 1000 円、その後マスタを 2000 円に変更した状態
        when(employeeRepository.findById(1L))
            .thenReturn(new EmployeeDTO(1L, "山田 太郎", new BigDecimal("2000")));
        when(payrollRepository.getAttendanceSummaryForEmployee(1L, MONTH))
            .thenReturn(new AttendanceSummary(1L, "山田 太郎", new BigDecimal("2000"), 60, 0, 0));
        when(payrollMonthService.isConfirmed(MONTH)).thenReturn(true);
        when(payrollRepository.findSavedHourlyWage(1L, MONTH)).thenReturn(Optional.of(new BigDecimal("1000")));

        PayrollDetailResponse detail = payrollService.getPayrollDetail(1L, MONTH);

        assertEquals(new BigDecimal("1000"), detail.baseHourlyWage());
        assertEquals(new BigDecimal("1000"), detail.grossPay());
    }

    private static PayrollRepository.DeductionRateRecord rate(String name, String value) {
        return new PayrollRepository.DeductionRateRecord(name, new BigDecimal(value));
    }
}
