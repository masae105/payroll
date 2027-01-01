package com.example.payroll.service;

import com.example.payroll.ai.GeminiClient;
import com.example.payroll.dto.PayrollDetailResponse;
import com.example.payroll.dto.PayrollExplanationResponse;
import com.example.payroll.dto.SavedPayroll;
import com.example.payroll.exception.ResourceNotFoundException;
import com.example.payroll.repository.ReportRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.YearMonth;
import java.util.Locale;
import java.util.Optional;

/**
 * 給与明細の説明アシスト。
 * <p>
 * 金額は既存の {@link PayrollService#getPayrollDetail} と保存済みの計算結果をそのまま使い、
 * AI には説明文の作成だけを任せる。
 */
@Service
public class PayrollExplanationService {

    private final PayrollService payrollService;
    private final ReportRepository reportRepository;
    private final GeminiClient geminiClient;

    public PayrollExplanationService(PayrollService payrollService, ReportRepository reportRepository, GeminiClient geminiClient) {
        this.payrollService = payrollService;
        this.reportRepository = reportRepository;
        this.geminiClient = geminiClient;
    }

    @Transactional(readOnly = true)
    public PayrollExplanationResponse explain(Long employeeId, String targetMonth) {
        String month = YearMonth.parse(targetMonth).toString(); // 不正形式は 400
        SavedPayroll saved = reportRepository.findSavedPayroll(employeeId, month)
            .orElseThrow(() -> new ResourceNotFoundException(
                month + " の給与計算結果が見つかりません（従業員ID: " + employeeId + "）。先に給与計算を実行してください。"));
        PayrollDetailResponse detail = payrollService.getPayrollDetail(employeeId, month);

        String mismatch = detail.grossPay().compareTo(saved.grossPay()) != 0 || detail.netPay().compareTo(saved.netPay()) != 0
            ? "保存済みの計算結果（総支給 " + yen(saved.grossPay()) + "）と現在の内訳（総支給 " + yen(detail.grossPay())
                + "）が一致しません。計算後に勤怠・時給が変更された可能性があるため、再計算を検討してください。"
            : null;

        if (!geminiClient.isAvailable()) {
            return response(detail, saved, fallbackExplanation(detail, saved), false,
                join("AI は無効です（GEMINI_API_KEY 未設定、または gemini.enabled=false）。内訳を整理した定型説明を表示しています。", mismatch));
        }
        Optional<String> text = geminiClient.generate(buildPrompt(detail, saved));
        return text
            .map(t -> response(detail, saved, t, true, mismatch))
            .orElseGet(() -> response(detail, saved, fallbackExplanation(detail, saved), false,
                join("AI の応答を取得できなかったため、内訳を整理した定型説明を表示しています。", mismatch)));
    }

    private static PayrollExplanationResponse response(
        PayrollDetailResponse d, SavedPayroll s, String text, boolean ai, String note
    ) {
        return new PayrollExplanationResponse(d.targetMonth(), d.employeeId(), d.employeeName(), text, ai, note, d, s);
    }

    private static String join(String a, String b) {
        return b == null ? a : a + " " + b;
    }

    static String fallbackExplanation(PayrollDetailResponse d, SavedPayroll s) {
        StringBuilder sb = new StringBuilder();
        sb.append(d.employeeName()).append(" さんの ").append(d.targetMonth()).append(" の給与は、")
            .append("総支給額 ").append(yen(d.grossPay())).append(" から控除 ").append(yen(d.totalDeduction()))
            .append(" を差し引いた、手取り ").append(yen(d.netPay())).append(" です。\n\n")
            .append("【計算に使った時給】").append(yen(d.baseHourlyWage()));
        if (s.baseHourlyWage() != null) {
            sb.append("（計算時点の時給：").append(yen(s.baseHourlyWage())).append("）");
        }
        sb.append("\n\n【支給の内訳】\n")
            .append("・基本給：通常勤務 ").append(hours(d.totalWorkMinutes())).append(" × 時給 ＝ ").append(yen(d.basePay())).append('\n')
            .append("・残業手当：残業 ").append(hours(d.totalOvertimeMinutes())).append(" × 時給 × 1.25 ＝ ").append(yen(d.overtimePay())).append('\n')
            .append("・深夜手当：深夜 ").append(hours(d.totalNightMinutes())).append(" × 時給 × 0.25 ＝ ").append(yen(d.nightPay())).append('\n')
            .append("・総支給額：").append(yen(d.grossPay()))
            .append("（端数を最後にまとめて切り捨てるため、各手当の合計と1円程度ずれることがあります）\n\n")
            .append("【控除の内訳】\n");
        if (d.deductions() == null || d.deductions().isEmpty()) {
            sb.append("・控除なし\n");
        } else {
            d.deductions().forEach(x -> sb.append("・").append(x.itemName()).append("（").append(x.rate().stripTrailingZeros().toPlainString())
                .append("%）：").append(yen(x.amount())).append('\n'));
        }
        sb.append("・控除合計：").append(yen(d.totalDeduction()));
        return sb.toString();
    }

    static String buildPrompt(PayrollDetailResponse d, SavedPayroll s) {
        StringBuilder sb = new StringBuilder();
        sb.append("あなたは従業員に給与明細を説明する担当者です。\n")
            .append("下の確定値だけを使い、「なぜ今月この総支給額・手取り額になったか」を、専門用語を避けた平易な日本語で説明してください。\n")
            .append("ルール：\n")
            .append("- 金額の再計算・新しい数値の推測はしない。示された金額をそのまま引用する\n")
            .append("- 最初に手取り額の結論を1文、その後に支給→控除→手取りの順で短く説明する（全体で400字程度まで）\n")
            .append("- 総支給額は「分×割増率」を合計してから最後に端数を切り捨てるため、各手当の合計と1円程度ずれることがある点に必要なら触れる\n")
            .append("- 控除は簡易的な固定料率であり、実際の社会保険料・税額とは異なる\n\n")
            .append("## 確定値（").append(d.employeeName()).append(" さん、").append(d.targetMonth()).append("）\n")
            .append("- 時給：").append(yen(d.baseHourlyWage()))
            .append(s.baseHourlyWage() == null ? "" : "（計算時点のスナップショット：" + yen(s.baseHourlyWage()) + "）").append('\n')
            .append("- 勤務時間：通常 ").append(hours(d.totalWorkMinutes()))
            .append("、残業 ").append(hours(d.totalOvertimeMinutes()))
            .append("、深夜 ").append(hours(d.totalNightMinutes())).append('\n')
            .append("- 基本給：").append(yen(d.basePay())).append('\n')
            .append("- 残業手当（1.25倍）：").append(yen(d.overtimePay())).append('\n')
            .append("- 深夜手当（0.25倍の上乗せ）：").append(yen(d.nightPay())).append('\n')
            .append("- 総支給額：").append(yen(d.grossPay())).append('\n');
        if (d.deductions() != null) {
            d.deductions().forEach(x -> sb.append("- 控除 ").append(x.itemName()).append("（")
                .append(x.rate().stripTrailingZeros().toPlainString()).append("%）：").append(yen(x.amount())).append('\n'));
        }
        sb.append("- 控除合計：").append(yen(d.totalDeduction())).append('\n')
            .append("- 差引支給額（手取り）：").append(yen(d.netPay())).append('\n');
        return sb.toString();
    }

    private static String yen(BigDecimal amount) {
        return amount == null ? "-" : NumberFormat.getNumberInstance(Locale.JAPAN).format(amount) + "円";
    }

    private static String hours(int minutes) {
        return minutes % 60 == 0 ? (minutes / 60) + "時間" : (minutes / 60) + "時間" + (minutes % 60) + "分";
    }
}
