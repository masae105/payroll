package com.example.payroll;

import com.example.payroll.controller.AttendanceController;
import com.example.payroll.dto.AttendanceRecord;
import com.example.payroll.dto.EmployeeDTO;
import com.example.payroll.dto.PayrollStatus;
import com.example.payroll.exception.GlobalExceptionHandler;
import com.example.payroll.repository.AttendanceRepository;
import com.example.payroll.repository.AuditLogRepository;
import com.example.payroll.repository.EmployeeRepository;
import com.example.payroll.repository.PayrollMonthRepository;
import com.example.payroll.repository.PayrollRepository;
import com.example.payroll.service.AttendanceService;
import com.example.payroll.service.AuditLogService;
import com.example.payroll.service.PayrollMonthService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class AttendanceControllerTest {

    @Mock
    private AttendanceRepository attendanceRepository;

    @Mock
    private EmployeeRepository employeeRepository;

    @Mock
    private PayrollMonthRepository payrollMonthRepository;

    @Mock
    private PayrollRepository payrollRepository;

    @Mock
    private AuditLogRepository auditLogRepository;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        AuditLogService auditLogService = new AuditLogService(auditLogRepository);
        AttendanceController controller = new AttendanceController(new AttendanceService(
            attendanceRepository,
            employeeRepository,
            new PayrollMonthService(payrollMonthRepository, payrollRepository, auditLogService),
            auditLogService));
        mockMvc = MockMvcBuilders.standaloneSetup(controller)
            .setControllerAdvice(new GlobalExceptionHandler())
            .build();
    }

    @Test
    void deleteReturnsNoContentWhenRecordExists() throws Exception {
        when(attendanceRepository.findById(1L)).thenReturn(Optional.of(record()));
        when(attendanceRepository.deleteById(1L)).thenReturn(1);

        mockMvc.perform(delete("/api/attendances/1"))
            .andExpect(status().isNoContent());
        verify(auditLogRepository).insert(
            "ATTENDANCE_DELETED", "ATTENDANCE", "1", "山田 太郎の 2026-12-01 の勤怠を削除");
    }

    @Test
    void deleteReturnsNotFoundWhenRecordIsMissing() throws Exception {
        when(attendanceRepository.findById(99L)).thenReturn(Optional.empty());

        mockMvc.perform(delete("/api/attendances/99"))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.status").value(404))
            .andExpect(jsonPath("$.error").value("Not Found"))
            .andExpect(jsonPath("$.message").value("勤怠データが見つかりません: 99"));
    }

    @Test
    void listRejectsInvalidMonth() throws Exception {
        mockMvc.perform(get("/api/attendances").param("month", "2026-13"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.message").value("対象月は YYYY-MM 形式で指定してください。"));
        verifyNoInteractions(attendanceRepository);
    }

    @ParameterizedTest
    @CsvSource({
        "workMinutes, -1", "workMinutes, 1441",
        "overtimeMinutes, -1", "overtimeMinutes, 1441",
        "nightMinutes, -1", "nightMinutes, 1441"
    })
    void registerRejectsOutOfRangeMinutes(String field, int minutes) throws Exception {
        String json = """
            {"employeeId": 1, "workDate": "2026-12-01", "%s": %d}
            """.formatted(field, minutes);

        mockMvc.perform(post("/api/attendances").contentType(MediaType.APPLICATION_JSON).content(json))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.status").value(400))
            .andExpect(jsonPath("$.message", containsString(minutes < 0 ? "0以上" : "1440以下")));
        verifyNoInteractions(attendanceRepository, employeeRepository);
    }

    @Test
    void registerRejectsMissingEmployeeIdAndWorkDate() throws Exception {
        String json = """
            {"workMinutes": 480, "overtimeMinutes": 0, "nightMinutes": 0}
            """;

        mockMvc.perform(post("/api/attendances").contentType(MediaType.APPLICATION_JSON).content(json))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.message", containsString("従業員IDは必須")))
            .andExpect(jsonPath("$.message", containsString("勤務日は必須")));
        verifyNoInteractions(attendanceRepository, employeeRepository);
    }

    @Test
    void registerAcceptsBoundaryMinutes() throws Exception {
        when(employeeRepository.findById(1L))
            .thenReturn(new EmployeeDTO(1L, "山田 太郎", new BigDecimal("1500")));
        when(attendanceRepository.upsertAttendance(1L, LocalDate.of(2026, 12, 1), 960, 480, 1440)).thenReturn(7L);
        String json = """
            {"employeeId": 1, "workDate": "2026-12-01",
             "workMinutes": 960, "overtimeMinutes": 480, "nightMinutes": 1440}
            """;

        mockMvc.perform(post("/api/attendances").contentType(MediaType.APPLICATION_JSON).content(json))
            .andExpect(status().isOk());
        verify(attendanceRepository).upsertAttendance(1L, LocalDate.of(2026, 12, 1), 960, 480, 1440);
        verify(auditLogRepository).insert("ATTENDANCE_SAVED", "ATTENDANCE", "7",
            "山田 太郎の 2026-12-01 の勤怠を保存（通常 960分・残業 480分・深夜 1440分）");
    }

    @Test
    void registerRejectsWorkPlusOvertimeOverOneDay() throws Exception {
        String json = """
            {"employeeId": 1, "workDate": "2026-12-01",
             "workMinutes": 960, "overtimeMinutes": 481, "nightMinutes": 0}
            """;

        mockMvc.perform(post("/api/attendances").contentType(MediaType.APPLICATION_JSON).content(json))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.message").value("通常勤務分と残業分の合計は1440分以内にしてください。"));
        verifyNoInteractions(attendanceRepository, employeeRepository);
    }

    @Test
    void registerIsBlockedForConfirmedMonth() throws Exception {
        when(employeeRepository.findById(1L))
            .thenReturn(new EmployeeDTO(1L, "山田 太郎", new BigDecimal("1500")));
        when(payrollMonthRepository.lockAndGetStatus("2026-12")).thenReturn(PayrollStatus.CONFIRMED);
        String json = """
            {"employeeId": 1, "workDate": "2026-12-01",
             "workMinutes": 480, "overtimeMinutes": 0, "nightMinutes": 0}
            """;

        mockMvc.perform(post("/api/attendances").contentType(MediaType.APPLICATION_JSON).content(json))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.error").value("Conflict"))
            .andExpect(jsonPath("$.message").value("2026-12 は確定済みのため変更できません。"));
        verifyNoInteractions(attendanceRepository, auditLogRepository);
    }

    @Test
    void deleteIsBlockedForConfirmedMonth() throws Exception {
        when(attendanceRepository.findById(1L)).thenReturn(Optional.of(record()));
        when(payrollMonthRepository.lockAndGetStatus("2026-12")).thenReturn(PayrollStatus.CONFIRMED);

        mockMvc.perform(delete("/api/attendances/1"))
            .andExpect(status().isConflict());
        verify(attendanceRepository, never()).deleteById(1L);
        verifyNoInteractions(auditLogRepository);
    }

    private AttendanceRecord record() {
        return new AttendanceRecord(1L, 1L, "山田 太郎", LocalDate.of(2026, 12, 1), 480, 0, 0);
    }
}
