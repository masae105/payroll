package com.example.payroll.controller;

import com.example.payroll.dto.AttendanceRequest;
import com.example.payroll.exception.ResourceNotFoundException;
import com.example.payroll.service.AttendanceService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/attendances")
public class AttendanceController {

    private final AttendanceService attendanceService;

    public AttendanceController(AttendanceService attendanceService) {
        this.attendanceService = attendanceService;
    }

    /**
     * 勤怠一覧を取得
     * GET /api/attendances?month=YYYY-MM&employeeId={任意}
     */
    @GetMapping
    public ResponseEntity<?> getAttendances(
        @RequestParam("month") String month,
        @RequestParam(name = "employeeId", required = false) Long employeeId
    ) {
        return ResponseEntity.ok(attendanceService.findAttendances(month, employeeId));
    }

    /**
     * 勤怠データを削除
     * DELETE /api/attendances/{id}
     */
    @DeleteMapping("/{id}")
    public ResponseEntity<?> deleteAttendance(@PathVariable("id") Long id) {
        if (!attendanceService.deleteAttendance(id)) {
            throw new ResourceNotFoundException("勤怠データが見つかりません: " + id);
        }
        return ResponseEntity.noContent().build();
    }

    /**
     * 勤怠データを登録
     * POST /api/attendances
     */
    @PostMapping
    public ResponseEntity<?> registerAttendance(@Valid @RequestBody AttendanceRequest request) {
        attendanceService.registerAttendance(request);
        return ResponseEntity.ok(new SuccessResponse("勤怠データが登録されました。"));
    }

    /**
     * 成功レスポンス
     */
    public record SuccessResponse(String message) {}
}
