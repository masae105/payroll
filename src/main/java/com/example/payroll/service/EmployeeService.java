package com.example.payroll.service;

import com.example.payroll.dto.AuditAction;
import com.example.payroll.dto.EmployeeDTO;
import com.example.payroll.dto.EmployeeRequest;
import com.example.payroll.exception.ResourceNotFoundException;
import com.example.payroll.repository.EmployeeRepository;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.text.DecimalFormat;

@Service
public class EmployeeService {

    private final EmployeeRepository employeeRepository;

    private final AuditLogService auditLogService;

    public EmployeeService(EmployeeRepository employeeRepository, AuditLogService auditLogService) {
        this.employeeRepository = employeeRepository;
        this.auditLogService = auditLogService;
    }

    @Transactional
    public EmployeeDTO create(EmployeeRequest request) {
        EmployeeDTO employee;
        try {
            employee = employeeRepository.insert(request.name().strip(), request.hourlyWage());
        } catch (DuplicateKeyException e) {
            throw duplicateName(request);
        }
        auditLogService.record(AuditAction.EMPLOYEE_CREATED, employee.id(), describe(employee) + "を登録");
        return employee;
    }

    @Transactional
    public EmployeeDTO update(Long id, EmployeeRequest request) {
        EmployeeDTO employee;
        try {
            employee = employeeRepository.update(id, request.name().strip(), request.hourlyWage())
                .orElseThrow(() -> new ResourceNotFoundException("従業員が見つかりません: " + id));
        } catch (DuplicateKeyException e) {
            throw duplicateName(request);
        }
        auditLogService.record(AuditAction.EMPLOYEE_UPDATED, employee.id(), describe(employee) + "に更新");
        return employee;
    }

    private String describe(EmployeeDTO employee) {
        String wage = new DecimalFormat("#,##0.##").format(employee.baseHourlyWage());
        return employee.name() + "（時給 " + wage + "円）";
    }

    private IllegalStateException duplicateName(EmployeeRequest request) {
        return new IllegalStateException("同じ氏名の従業員がすでに登録されています: " + request.name().strip());
    }
}
