package com.example.payroll.controller;

import com.example.payroll.dto.PayrollDetailResponse;
import com.example.payroll.dto.PayrollResult;
import com.example.payroll.dto.PayrollStatusResponse;
import com.example.payroll.service.PayrollMonthService;
import com.example.payroll.service.PayrollService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/payrolls")
public class PayrollController {

    private final PayrollService payrollService;

    private final PayrollMonthService payrollMonthService;

    public PayrollController(PayrollService payrollService, PayrollMonthService payrollMonthService) {
        this.payrollService = payrollService;
        this.payrollMonthService = payrollMonthService;
    }

    /**
     * 月次ステータスを取得
     * GET /api/payrolls/status?month=YYYY-MM
     */
    @GetMapping("/status")
    public ResponseEntity<PayrollStatusResponse> getStatus(@RequestParam String month) {
        return ResponseEntity.ok(payrollMonthService.getStatus(month));
    }

    /**
     * 月次確定（ロック）
     * POST /api/payrolls/confirm?month=YYYY-MM
     */
    @PostMapping("/confirm")
    public ResponseEntity<PayrollStatusResponse> confirm(@RequestParam String month) {
        return ResponseEntity.ok(payrollMonthService.confirm(month));
    }

    /**
     * 月次給与を計算
     * POST /api/payrolls/calculate?month=YYYY-MM
     */
    @PostMapping("/calculate")
    public ResponseEntity<List<PayrollResult>> calculateMonthlyPayroll(
        @RequestParam String month
    ) {
        List<PayrollResult> results = payrollService.calculateMonthlyPayroll(month);
        return ResponseEntity.ok(results);
    }

    /**
     * 給与計算履歴を取得（再計算なし）
     * GET /api/payrolls?month=YYYY-MM
     */
    @GetMapping
    public ResponseEntity<List<PayrollResult>> getPayrollsByMonth(
        @RequestParam String month
    ) {
        List<PayrollResult> results = payrollService.getPayrollsByMonth(month);
        return ResponseEntity.ok(results);
    }

    /**
     * 給与明細の内訳を取得
     * GET /api/payrolls/{employeeId}/detail?month=YYYY-MM
     */
    @GetMapping("/{employeeId}/detail")
    public ResponseEntity<PayrollDetailResponse> getPayrollDetail(
        @PathVariable Long employeeId,
        @RequestParam String month
    ) {
        PayrollDetailResponse detail = payrollService.getPayrollDetail(employeeId, month);
        return ResponseEntity.ok(detail);
    }
}
