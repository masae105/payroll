package com.example.payroll;

import com.example.payroll.ai.GeminiClient;
import com.example.payroll.controller.AiController;
import com.example.payroll.dto.AuditLog;
import com.example.payroll.dto.PayrollDetailResponse;
import com.example.payroll.dto.SavedPayroll;
import com.example.payroll.exception.GlobalExceptionHandler;
import com.example.payroll.repository.ReportRepository;
import com.example.payroll.service.AuditLogSummaryService;
import com.example.payroll.service.PayrollExplanationService;
import com.example.payroll.service.PayrollService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class AiExplainAndAuditControllerTest {

    @Mock
    private PayrollService payrollService;

    @Mock
    private ReportRepository reportRepository;

    @Mock
    private GeminiClient geminiClient;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        AiController controller = new AiController(null, null,
            new PayrollExplanationService(payrollService, reportRepository, geminiClient),
            new AuditLogSummaryService(reportRepository, geminiClient));
        mockMvc = MockMvcBuilders.standaloneSetup(controller)
            .setControllerAdvice(new GlobalExceptionHandler())
            .build();
    }

    private static final LocalDateTime AT = LocalDateTime.of(2026, 12, 31, 12, 0);

    private void givenPayroll() {
        when(reportRepository.findSavedPayroll(1L, "2026-12")).thenReturn(Optional.of(new SavedPayroll(
            1L, "山田", "2026-12", new BigDecimal("1000.00"),
            new BigDecimal("8750"), new BigDecimal("875"), new BigDecimal("7875"), AT)));
        when(payrollService.getPayrollDetail(1L, "2026-12")).thenReturn(new PayrollDetailResponse(
            1L, "山田", "2026-12", new BigDecimal("1000.00"), 500, 0, 100,
            new BigDecimal("8333"), new BigDecimal("0"), new BigDecimal("416"), new BigDecimal("8750"),
            List.of(new PayrollDetailResponse.DeductionDetail("健康保険", new BigDecimal("10.00"), new BigDecimal("875"))),
            new BigDecimal("875"), new BigDecimal("7875")));
    }

    // ===== 給与明細の説明 =====

    @Test
    void explainUsesAiWhenAvailable() throws Exception {
        givenPayroll();
        when(geminiClient.isAvailable()).thenReturn(true);
        when(geminiClient.generate(contains("7,875円"))).thenReturn(Optional.of("今月の手取りは7,875円です。"));

        mockMvc.perform(get("/api/ai/explain-payroll").param("month", "2026-12").param("employeeId", "1"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.aiGenerated").value(true))
            .andExpect(jsonPath("$.explanation").value("今月の手取りは7,875円です。"))
            .andExpect(jsonPath("$.detail.netPay").value(7875))
            .andExpect(jsonPath("$.saved.baseHourlyWage").value(1000.00));
    }

    @Test
    void explainFallsBackWhenAiDisabled() throws Exception {
        givenPayroll();
        when(geminiClient.isAvailable()).thenReturn(false);

        mockMvc.perform(get("/api/ai/explain-payroll").param("month", "2026-12").param("employeeId", "1"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.aiGenerated").value(false))
            .andExpect(jsonPath("$.aiNote").value(containsString("AI は無効です")))
            .andExpect(jsonPath("$.explanation").value(containsString("手取り 7,875円")))
            .andExpect(jsonPath("$.explanation").value(containsString("健康保険（10%）：875円")));
        verify(geminiClient, never()).generate(anyString());
    }

    @Test
    void explainFallsBackWhenAiFails() throws Exception {
        givenPayroll();
        when(geminiClient.isAvailable()).thenReturn(true);
        when(geminiClient.generate(anyString())).thenReturn(Optional.empty());

        mockMvc.perform(get("/api/ai/explain-payroll").param("month", "2026-12").param("employeeId", "1"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.aiGenerated").value(false))
            .andExpect(jsonPath("$.aiNote").value(containsString("応答を取得できなかった")));
    }

    @Test
    void explainReturns404WhenPayrollNotFound() throws Exception {
        when(reportRepository.findSavedPayroll(99L, "2026-12")).thenReturn(Optional.empty());

        mockMvc.perform(get("/api/ai/explain-payroll").param("month", "2026-12").param("employeeId", "99"))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.status").value(404));
        verifyNoInteractions(payrollService, geminiClient);
    }

    @ParameterizedTest
    @ValueSource(strings = {"2026-13", "2026/12", "abc"})
    void explainReturns400ForInvalidMonth(String month) throws Exception {
        mockMvc.perform(get("/api/ai/explain-payroll").param("month", month).param("employeeId", "1"))
            .andExpect(status().isBadRequest());
        verifyNoInteractions(reportRepository, payrollService, geminiClient);
    }

    // ===== 監査ログ要約 =====

    private static List<AuditLog> logs() {
        return List.of(
            new AuditLog(1L, "EMPLOYEE_UPDATED", "EMPLOYEE", "1", "山田（時給 1,100円）に更新", AT.minusDays(2)),
            new AuditLog(2L, "ATTENDANCE_SAVED", "ATTENDANCE", "10", "2026-12-10 山田 の勤怠を登録", AT.minusDays(1)),
            new AuditLog(3L, "PAYROLL_CONFIRMED", "PAYROLL", "2026-12", "2026-12 の給与を確定", AT));
    }

    @Test
    void auditSummaryUsesAiWhenAvailable() throws Exception {
        when(reportRepository.findAuditLogsByMonth("2026-12")).thenReturn(logs());
        when(geminiClient.isAvailable()).thenReturn(true);
        when(geminiClient.generate(contains("2026-12 の給与を確定"))).thenReturn(Optional.of("・時給変更が1件あります"));

        mockMvc.perform(get("/api/ai/summarize-audit-logs").param("month", "2026-12"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.aiGenerated").value(true))
            .andExpect(jsonPath("$.totalCount").value(3))
            .andExpect(jsonPath("$.countsByAction.EMPLOYEE_UPDATED").value(1))
            .andExpect(jsonPath("$.summary").value("・時給変更が1件あります"));
    }

    @Test
    void auditSummaryFallsBackWhenAiDisabled() throws Exception {
        when(reportRepository.findAuditLogsByMonth("2026-12")).thenReturn(logs());
        when(geminiClient.isAvailable()).thenReturn(false);

        mockMvc.perform(get("/api/ai/summarize-audit-logs").param("month", "2026-12"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.aiGenerated").value(false))
            .andExpect(jsonPath("$.aiNote").isNotEmpty())
            .andExpect(jsonPath("$.summary").value(containsString("計 3 件")))
            .andExpect(jsonPath("$.summary").value(containsString("月次確定：1 件")))
            .andExpect(jsonPath("$.summary").value(containsString("山田（時給 1,100円）に更新")));
    }

    @Test
    void auditSummaryFallsBackWhenAiFails() throws Exception {
        when(reportRepository.findAuditLogsByMonth("2026-12")).thenReturn(logs());
        when(geminiClient.isAvailable()).thenReturn(true);
        when(geminiClient.generate(anyString())).thenReturn(Optional.empty());

        mockMvc.perform(get("/api/ai/summarize-audit-logs").param("month", "2026-12"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.aiGenerated").value(false))
            .andExpect(jsonPath("$.summary").value(containsString("計 3 件")));
    }

    @Test
    void auditSummaryReturnsMessageWhenNoLogs() throws Exception {
        when(reportRepository.findAuditLogsByMonth("2026-11")).thenReturn(List.of());

        mockMvc.perform(get("/api/ai/summarize-audit-logs").param("month", "2026-11"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.totalCount").value(0))
            .andExpect(jsonPath("$.summary").value(containsString("操作履歴はありません")));
        verifyNoInteractions(geminiClient);
    }

    @Test
    void auditSummaryReturns400ForInvalidMonth() throws Exception {
        mockMvc.perform(get("/api/ai/summarize-audit-logs").param("month", "2026-13"))
            .andExpect(status().isBadRequest());
        verifyNoInteractions(reportRepository, geminiClient);
    }
}
