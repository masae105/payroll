package com.example.payroll;

import com.example.payroll.ai.GeminiClient;
import com.example.payroll.controller.AiController;
import com.example.payroll.dto.AttendanceSummary;
import com.example.payroll.dto.PayrollResult;
import com.example.payroll.exception.GlobalExceptionHandler;
import com.example.payroll.repository.AnomalyRepository;
import com.example.payroll.repository.PayrollRepository;
import com.example.payroll.repository.ReportRepository;
import com.example.payroll.service.AiQueryService;
import com.example.payroll.service.AnomalyDetectionService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class AiQueryControllerTest {

    @Mock
    private PayrollRepository payrollRepository;

    @Mock
    private ReportRepository reportRepository;

    @Mock
    private AnomalyRepository anomalyRepository;

    @Mock
    private GeminiClient geminiClient;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        AiController controller = new AiController(
            new AnomalyDetectionService(payrollRepository, anomalyRepository, geminiClient),
            new AiQueryService(payrollRepository, reportRepository, geminiClient),
            null, null);
        mockMvc = MockMvcBuilders.standaloneSetup(controller)
            .setControllerAdvice(new GlobalExceptionHandler())
            .build();
    }

    private static PayrollResult payroll(long id, String name, String month, String gross) {
        BigDecimal g = new BigDecimal(gross);
        BigDecimal d = g.divide(BigDecimal.TEN);
        return new PayrollResult(id, name, month, g, d, g.subtract(d), LocalDateTime.of(2026, 12, 31, 12, 0));
    }

    private void givenData() {
        when(payrollRepository.findPayrollsByMonth("2026-12")).thenReturn(List.of(
            payroll(1, "山田", "2026-12", "250000"), payroll(2, "佐藤", "2026-12", "200000")));
        when(payrollRepository.findPayrollsByMonth("2026-11")).thenReturn(List.of(
            payroll(1, "山田", "2026-11", "220000"), payroll(2, "佐藤", "2026-11", "200000")));
        when(payrollRepository.getAttendanceSummary("2026-12")).thenReturn(List.of(
            new AttendanceSummary(1L, "山田", new BigDecimal("1200"), 9600, 1800, 300),
            new AttendanceSummary(2L, "佐藤", new BigDecimal("1200"), 9600, 300, 0)));
        when(payrollRepository.getAttendanceSummary("2026-11")).thenReturn(List.of(
            new AttendanceSummary(1L, "山田", new BigDecimal("1200"), 9600, 300, 0),
            new AttendanceSummary(2L, "佐藤", new BigDecimal("1200"), 9600, 300, 0)));
    }

    private static final String BODY = """
        {"month": "2026-12", "question": "先月と比べて総支給額が上がった理由は？"}
        """;

    @Test
    void returnsAiAnswerWhenAvailable() throws Exception {
        givenData();
        when(geminiClient.isAvailable()).thenReturn(true);
        when(geminiClient.generate(contains("先月と比べて総支給額が上がった理由は？")))
            .thenReturn(Optional.of("山田さんの残業増加が主な理由です。"));

        mockMvc.perform(post("/api/ai/query").contentType(MediaType.APPLICATION_JSON).content(BODY))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.month").value("2026-12"))
            .andExpect(jsonPath("$.previousMonth").value("2026-11"))
            .andExpect(jsonPath("$.aiGenerated").value(true))
            .andExpect(jsonPath("$.answer").value("山田さんの残業増加が主な理由です。"))
            .andExpect(jsonPath("$.current.totalGrossPay").value(450000))
            .andExpect(jsonPath("$.previous.totalGrossPay").value(420000));
    }

    @Test
    void returnsFallbackWhenAiDisabled() throws Exception {
        givenData();
        when(geminiClient.isAvailable()).thenReturn(false);

        mockMvc.perform(post("/api/ai/query").contentType(MediaType.APPLICATION_JSON).content(BODY))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.aiGenerated").value(false))
            .andExpect(jsonPath("$.aiNote").isNotEmpty())
            .andExpect(jsonPath("$.answer").value(containsString("420,000円 → 450,000円")))
            .andExpect(jsonPath("$.answer").value(containsString("残業時間 上位")))
            .andExpect(jsonPath("$.answer").value(containsString("山田：+30,000円")));
        verify(geminiClient, never()).generate(anyString());
    }

    @Test
    void returnsFallbackWhenAiFails() throws Exception {
        givenData();
        when(geminiClient.isAvailable()).thenReturn(true);
        when(geminiClient.generate(anyString())).thenReturn(Optional.empty());

        mockMvc.perform(post("/api/ai/query").contentType(MediaType.APPLICATION_JSON).content(BODY))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.aiGenerated").value(false))
            .andExpect(jsonPath("$.aiNote").value(containsString("応答を取得できなかった")))
            .andExpect(jsonPath("$.answer").value(containsString("総支給額")));
    }

    @Test
    void usesLatestPayrollMonthWhenMonthOmitted() throws Exception {
        givenData();
        when(reportRepository.findLatestPayrollMonth()).thenReturn(Optional.of("2026-12"));
        when(geminiClient.isAvailable()).thenReturn(false);

        mockMvc.perform(post("/api/ai/query").contentType(MediaType.APPLICATION_JSON)
                .content("{\"question\": \"今月のサマリー\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.month").value("2026-12"));
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "{\"month\": \"2026-12\", \"question\": \"\"}",
        "{\"month\": \"2026-12\", \"question\": \"   \"}",
        "{\"month\": \"2026-12\"}"
    })
    void rejectsBlankQuestion(String body) throws Exception {
        mockMvc.perform(post("/api/ai/query").contentType(MediaType.APPLICATION_JSON).content(body))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.status").value(400));
        verifyNoInteractions(payrollRepository, reportRepository, geminiClient);
    }

    @Test
    void rejectsTooLongQuestion() throws Exception {
        String body = "{\"month\": \"2026-12\", \"question\": \"" + "あ".repeat(501) + "\"}";
        mockMvc.perform(post("/api/ai/query").contentType(MediaType.APPLICATION_JSON).content(body))
            .andExpect(status().isBadRequest());
        verifyNoInteractions(payrollRepository, reportRepository, geminiClient);
    }

    @ParameterizedTest
    @ValueSource(strings = {"2026-13", "2026/12", "abc", "2026-1"})
    void rejectsInvalidMonth(String month) throws Exception {
        String body = "{\"month\": \"" + month + "\", \"question\": \"今月のサマリー\"}";
        mockMvc.perform(post("/api/ai/query").contentType(MediaType.APPLICATION_JSON).content(body))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.message").value("対象月は YYYY-MM 形式で指定してください。"));
        verifyNoInteractions(payrollRepository, reportRepository, geminiClient);
    }
}
