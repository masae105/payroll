package com.example.payroll.service;

import com.example.payroll.dto.AttendanceRecord;
import com.example.payroll.dto.AttendanceRequest;
import com.example.payroll.dto.AuditAction;
import com.example.payroll.dto.EmployeeDTO;
import com.example.payroll.repository.AttendanceRepository;
import com.example.payroll.repository.EmployeeRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;


import java.time.YearMonth;
import java.util.List;

@Service
public class AttendanceService {

    private final AttendanceRepository attendanceRepository;
    private final EmployeeRepository employeeRepository;

    private final PayrollMonthService payrollMonthService;
    private final AuditLogService auditLogService;

    public AttendanceService(
        AttendanceRepository attendanceRepository,
        EmployeeRepository employeeRepository,
        PayrollMonthService payrollMonthService,
        AuditLogService auditLogService
    ) {
        this.attendanceRepository = attendanceRepository;
        this.employeeRepository = employeeRepository;
        this.payrollMonthService = payrollMonthService;
        this.auditLogService = auditLogService;
    }

    /**
     * 指定月の勤怠一覧を取得
     */
    public List<AttendanceRecord> findAttendances(String targetMonth, Long employeeId) {
        // 形式が不正な場合は DateTimeParseException
        YearMonth.parse(targetMonth);
        return attendanceRepository.findByMonth(targetMonth, employeeId);
    }

    /**
     * 勤怠データを削除（対象がない場合は false）
     */
    @Transactional
    public boolean deleteAttendance(Long id) {
        AttendanceRecord record = attendanceRepository.findById(id).orElse(null);
        if (record == null) {
            return false;
        }
        payrollMonthService.assertEditable(YearMonth.from(record.workDate()).toString());
        if (attendanceRepository.deleteById(id) == 0) {
            return false;
        }
        auditLogService.record(AuditAction.ATTENDANCE_DELETED, id,
            record.employeeName() + "の " + record.workDate() + " の勤怠を削除");
        return true;
    }

    /**
     * 勤怠データを登録（UPSERT）
     */
    @Transactional
    public void registerAttendance(AttendanceRequest request) {
        // バリデーション
        if (request.employeeId() == null || request.employeeId() <= 0) {
            throw new IllegalArgumentException("従業員IDは必須で、0より大きい値を指定してください。");
        }

        if (request.workDate() == null) {
            throw new IllegalArgumentException("勤務日は必須です。");
        }

        if (request.workMinutes() == null || request.workMinutes() < 0) {
            throw new IllegalArgumentException("通常勤務分は0以上の値を指定してください。");
        }

        if (request.overtimeMinutes() == null || request.overtimeMinutes() < 0) {
            throw new IllegalArgumentException("残業分は0以上の値を指定してください。");
        }

        if (request.nightMinutes() == null || request.nightMinutes() < 0) {
            throw new IllegalArgumentException("深夜勤務分は0以上の値を指定してください。");
        }

        // 従業員の存在確認
        EmployeeDTO employee = employeeRepository.findById(request.employeeId());
        if (employee == null) {
            throw new IllegalArgumentException("従業員が見つかりません: " + request.employeeId());
        }

        payrollMonthService.assertEditable(YearMonth.from(request.workDate()).toString());

        // UPSERT
        long attendanceId = attendanceRepository.upsertAttendance(
            request.employeeId(),
            request.workDate(),
            request.workMinutes(),
            request.overtimeMinutes(),
            request.nightMinutes()
        );
        auditLogService.record(AuditAction.ATTENDANCE_SAVED, attendanceId,
            "%sの %s の勤怠を保存（通常 %d分・残業 %d分・深夜 %d分）".formatted(
                employee.name(), request.workDate(),
                request.workMinutes(), request.overtimeMinutes(), request.nightMinutes()));
    }
}
