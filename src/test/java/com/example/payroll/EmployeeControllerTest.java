package com.example.payroll;

import com.example.payroll.controller.EmployeeController;
import com.example.payroll.dto.EmployeeDTO;
import com.example.payroll.exception.GlobalExceptionHandler;
import com.example.payroll.repository.AuditLogRepository;
import com.example.payroll.repository.EmployeeRepository;
import com.example.payroll.service.AuditLogService;
import com.example.payroll.service.EmployeeService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.math.BigDecimal;
import java.util.Optional;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class EmployeeControllerTest {

    private static final String VALID = """
        {"name": " 鈴木 一郎 ", "hourlyWage": 1200}
        """;

    @Mock
    private EmployeeRepository employeeRepository;

    @Mock
    private AuditLogRepository auditLogRepository;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        EmployeeController controller = new EmployeeController(employeeRepository,
            new EmployeeService(employeeRepository, new AuditLogService(auditLogRepository)));
        mockMvc = MockMvcBuilders.standaloneSetup(controller)
            .setControllerAdvice(new GlobalExceptionHandler())
            .build();
    }

    @Test
    void createsEmployee() throws Exception {
        when(employeeRepository.insert("鈴木 一郎", new BigDecimal("1200")))
            .thenReturn(new EmployeeDTO(3L, "鈴木 一郎", new BigDecimal("1200")));

        mockMvc.perform(post("/api/employees").contentType(MediaType.APPLICATION_JSON).content(VALID))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.id").value(3))
            .andExpect(jsonPath("$.name").value("鈴木 一郎"));
        verify(auditLogRepository).insert(
            "EMPLOYEE_CREATED", "EMPLOYEE", "3", "鈴木 一郎（時給 1,200円）を登録");
    }

    @Test
    void updatesEmployee() throws Exception {
        when(employeeRepository.update(1L, "鈴木 一郎", new BigDecimal("1200")))
            .thenReturn(Optional.of(new EmployeeDTO(1L, "鈴木 一郎", new BigDecimal("1200"))));

        mockMvc.perform(put("/api/employees/1").contentType(MediaType.APPLICATION_JSON).content(VALID))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.baseHourlyWage").value(1200));
        verify(auditLogRepository).insert(
            "EMPLOYEE_UPDATED", "EMPLOYEE", "1", "鈴木 一郎（時給 1,200円）に更新");
    }

    @Test
    void updateReturnsNotFoundForUnknownId() throws Exception {
        when(employeeRepository.update(99L, "鈴木 一郎", new BigDecimal("1200"))).thenReturn(Optional.empty());

        mockMvc.perform(put("/api/employees/99").contentType(MediaType.APPLICATION_JSON).content(VALID))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.message").value("従業員が見つかりません: 99"));
        verifyNoInteractions(auditLogRepository);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "{\"name\": \"\", \"hourlyWage\": 1200}",
        "{\"name\": \"  \", \"hourlyWage\": 1200}",
        "{\"name\": \"A\", \"hourlyWage\": 0}",
        "{\"name\": \"A\", \"hourlyWage\": 100001}",
        "{\"name\": \"A\", \"hourlyWage\": 1000.005}",
        "{\"name\": \"A\"}"
    })
    void rejectsInvalidInput(String json) throws Exception {
        mockMvc.perform(post("/api/employees").contentType(MediaType.APPLICATION_JSON).content(json))
            .andExpect(status().isBadRequest());
        mockMvc.perform(put("/api/employees/1").contentType(MediaType.APPLICATION_JSON).content(json))
            .andExpect(status().isBadRequest());
        verifyNoInteractions(employeeRepository);
    }

    @Test
    void duplicateNameReturnsConflict() throws Exception {
        when(employeeRepository.insert("鈴木 一郎", new BigDecimal("1200")))
            .thenThrow(new DuplicateKeyException("employees_name_key"));

        mockMvc.perform(post("/api/employees").contentType(MediaType.APPLICATION_JSON).content(VALID))
            .andExpect(status().isConflict());
        verifyNoInteractions(auditLogRepository);
    }
}
