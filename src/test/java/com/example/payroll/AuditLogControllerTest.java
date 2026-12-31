package com.example.payroll;

import com.example.payroll.controller.AuditLogController;
import com.example.payroll.dto.AuditLog;
import com.example.payroll.exception.GlobalExceptionHandler;
import com.example.payroll.repository.AuditLogRepository;
import com.example.payroll.service.AuditLogService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.LocalDateTime;
import java.util.List;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class AuditLogControllerTest {

    @Mock
    private AuditLogRepository auditLogRepository;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders
            .standaloneSetup(new AuditLogController(new AuditLogService(auditLogRepository)))
            .setControllerAdvice(new GlobalExceptionHandler())
            .build();
    }

    @Test
    void returnsLatest50LogsByDefault() throws Exception {
        when(auditLogRepository.findLatest(50)).thenReturn(List.of(new AuditLog(
            1L, "PAYROLL_CONFIRMED", "PAYROLL", "2026-12", "2026-12 の給与を確定",
            LocalDateTime.of(2026, 12, 31, 12, 0))));

        mockMvc.perform(get("/api/audit-logs"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].action").value("PAYROLL_CONFIRMED"))
            .andExpect(jsonPath("$[0].targetId").value("2026-12"))
            .andExpect(jsonPath("$[0].summary").value("2026-12 の給与を確定"));
    }

    @Test
    void capsLargeLimit() throws Exception {
        mockMvc.perform(get("/api/audit-logs").param("limit", "100000"))
            .andExpect(status().isOk());
        verify(auditLogRepository).findLatest(500);
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "-1", "abc"})
    void rejectsInvalidLimit(String limit) throws Exception {
        mockMvc.perform(get("/api/audit-logs").param("limit", limit))
            .andExpect(status().isBadRequest());
        verifyNoInteractions(auditLogRepository);
    }
}
