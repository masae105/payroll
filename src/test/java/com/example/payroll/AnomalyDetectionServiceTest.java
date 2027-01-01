package com.example.payroll;

import com.example.payroll.ai.GeminiClient;
import com.example.payroll.dto.AnomalyCheckResponse;
import com.example.payroll.dto.AnomalyFinding;
import com.example.payroll.dto.AttendanceSummary;
import com.example.payroll.dto.LongWorkday;
import com.example.payroll.repository.AnomalyRepository;
import com.example.payroll.repository.PayrollRepository;
import com.example.payroll.service.AnomalyDetectionService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AnomalyDetectionServiceTest {

    @Mock
    private PayrollRepository payrollRepository;

    @Mock
    private AnomalyRepository anomalyRepository;

    @Mock
    private GeminiClient geminiClient;

    private AnomalyDetectionService service;

    @BeforeEach
    void setUp() {
        service = new AnomalyDetectionService(payrollRepository, anomalyRepository, geminiClient);
    }

    private static AttendanceSummary summary(long id, String name, int work, int overtime, int night) {
        return new AttendanceSummary(id, name, new BigDecimal("1000"), work, overtime, night);
    }

    private void givenData() {
        when(payrollRepository.getAttendanceSummary("2026-12")).thenReturn(List.of(
            summary(1, "山田", 9600, 2880, 600),   // 残業48h（45h超・急増）、深夜10h
            summary(2, "佐藤", 9600, 600, 60)));
        when(payrollRepository.getAttendanceSummary("2026-11")).thenReturn(List.of(
            summary(1, "山田", 9600, 900, 0),
            summary(2, "佐藤", 9600, 600, 60)));
        when(anomalyRepository.findLongWorkdays("2026-12", 720)).thenReturn(List.of(
            new LongWorkday(2L, "佐藤", LocalDate.of(2026, 12, 10), 780)));
    }

    @Test
    void returnsRuleBasedFindingsAndFallbackWhenAiUnavailable() {
        givenData();
        when(geminiClient.isAvailable()).thenReturn(false);

        AnomalyCheckResponse res = service.check("2026-12");

        assertEquals("2026-11", res.previousMonth());
        assertFalse(res.aiGenerated());
        assertNotNull(res.aiNote());
        List<String> types = res.findings().stream().map(AnomalyFinding::type).toList();
        assertTrue(types.contains("OVERTIME_OVER_45H"));
        assertTrue(types.contains("OVERTIME_SURGE"));
        assertTrue(types.contains("NIGHT_SURGE"));
        assertTrue(types.contains("NIGHT_CONCENTRATION"));
        assertTrue(types.contains("LONG_WORKDAY"));
        assertTrue(res.summary().contains("2026-12"));
        verify(geminiClient, never()).generate(anyString());
    }

    @Test
    void usesAiSummaryWhenAvailable() {
        givenData();
        when(geminiClient.isAvailable()).thenReturn(true);
        when(geminiClient.generate(anyString())).thenReturn(Optional.of("山田さんの残業を確認してください。"));

        AnomalyCheckResponse res = service.check("2026-12");

        assertTrue(res.aiGenerated());
        assertEquals("山田さんの残業を確認してください。", res.summary());
    }

    @Test
    void fallsBackWhenAiCallFails() {
        givenData();
        when(geminiClient.isAvailable()).thenReturn(true);
        when(geminiClient.generate(anyString())).thenReturn(Optional.empty());

        AnomalyCheckResponse res = service.check("2026-12");

        assertFalse(res.aiGenerated());
        assertFalse(res.findings().isEmpty());
    }

    @Test
    void noFindingsForStableMonth() {
        when(payrollRepository.getAttendanceSummary("2026-12")).thenReturn(List.of(summary(1, "山田", 9600, 600, 0)));
        when(payrollRepository.getAttendanceSummary("2026-11")).thenReturn(List.of(summary(1, "山田", 9600, 600, 0)));
        when(anomalyRepository.findLongWorkdays("2026-12", 720)).thenReturn(List.of());
        when(geminiClient.isAvailable()).thenReturn(false);

        assertTrue(service.check("2026-12").findings().isEmpty());
    }

    @Test
    void rejectsInvalidMonth() {
        assertThrows(DateTimeParseException.class, () -> service.check("2026-13"));
        verifyNoInteractions(payrollRepository, anomalyRepository, geminiClient);
    }
}
