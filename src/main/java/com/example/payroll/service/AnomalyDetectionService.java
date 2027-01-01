package com.example.payroll.service;

import com.example.payroll.ai.GeminiClient;
import com.example.payroll.dto.AnomalyCheckResponse;
import com.example.payroll.dto.AnomalyFinding;
import com.example.payroll.dto.AttendanceSummary;
import com.example.payroll.dto.LongWorkday;
import com.example.payroll.repository.AnomalyRepository;
import com.example.payroll.repository.PayrollRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.YearMonth;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 確定前チェック（異常検知）。
 * <p>
 * 異常候補の抽出は Java 側のルールで行い、AI には要約コメントの作成だけを任せる。
 * 金額の計算・判定は AI に渡さない。
 */
@Service
public class AnomalyDetectionService {

    /** 残業の先月比：+50% 以上 */
    static final int OVERTIME_SURGE_PERCENT = 50;
    /** 残業の先月比：+10時間以上 */
    static final int OVERTIME_SURGE_MIN_INCREASE = 10 * 60;
    /** 月45時間超 */
    static final int OVERTIME_MONTHLY_LIMIT = 45 * 60;
    /** 深夜の先月比：+50% 以上 かつ +5時間以上 */
    static final int NIGHT_SURGE_PERCENT = 50;
    static final int NIGHT_SURGE_MIN_INCREASE = 5 * 60;
    /** 深夜の偏り：1人が全体の50%以上 かつ 5時間以上 */
    static final int NIGHT_CONCENTRATION_PERCENT = 50;
    static final int NIGHT_CONCENTRATION_MIN = 5 * 60;
    /** 1日の労働時間（通常 + 残業）が12時間以上 */
    static final int LONG_WORKDAY_MINUTES = 12 * 60;

    private final PayrollRepository payrollRepository;
    private final AnomalyRepository anomalyRepository;
    private final GeminiClient geminiClient;

    public AnomalyDetectionService(
        PayrollRepository payrollRepository,
        AnomalyRepository anomalyRepository,
        GeminiClient geminiClient
    ) {
        this.payrollRepository = payrollRepository;
        this.anomalyRepository = anomalyRepository;
        this.geminiClient = geminiClient;
    }

    @Transactional(readOnly = true)
    public AnomalyCheckResponse check(String targetMonth) {
        YearMonth month = YearMonth.parse(targetMonth); // 不正形式は 400
        String current = month.toString();
        String previous = month.minusMonths(1).toString();

        List<AttendanceSummary> currentSummaries = payrollRepository.getAttendanceSummary(current);
        List<AttendanceSummary> previousSummaries = payrollRepository.getAttendanceSummary(previous);
        List<LongWorkday> longWorkdays = anomalyRepository.findLongWorkdays(current, LONG_WORKDAY_MINUTES);

        List<AnomalyFinding> findings = detect(currentSummaries, previousSummaries, longWorkdays);

        if (!geminiClient.isAvailable()) {
            return new AnomalyCheckResponse(current, previous, findings, fallbackSummary(current, findings),
                false, "AI は無効です（GEMINI_API_KEY 未設定、または gemini.enabled=false）。ルールベースの結果のみ表示しています。");
        }

        Optional<String> aiSummary = geminiClient.generate(
            buildPrompt(current, previous, currentSummaries, previousSummaries, findings));
        return aiSummary
            .map(text -> new AnomalyCheckResponse(current, previous, findings, text, true, null))
            .orElseGet(() -> new AnomalyCheckResponse(current, previous, findings, fallbackSummary(current, findings),
                false, "AI の応答を取得できなかったため、定型コメントを表示しています。"));
    }

    /** ルールベースの異常候補抽出（DB・AI に依存しない純粋な処理） */
    static List<AnomalyFinding> detect(
        List<AttendanceSummary> currentSummaries,
        List<AttendanceSummary> previousSummaries,
        List<LongWorkday> longWorkdays
    ) {
        Map<Long, AttendanceSummary> prevById = previousSummaries.stream()
            .collect(Collectors.toMap(AttendanceSummary::employeeId, Function.identity(), (a, b) -> a));
        int totalNight = currentSummaries.stream().mapToInt(AttendanceSummary::totalNightMinutes).sum();
        long nightWorkers = currentSummaries.stream().filter(s -> s.totalNightMinutes() > 0).count();

        List<AnomalyFinding> findings = new ArrayList<>();
        for (AttendanceSummary cur : currentSummaries) {
            AttendanceSummary prev = prevById.get(cur.employeeId());
            int prevOvertime = prev == null ? 0 : prev.totalOvertimeMinutes();
            int prevNight = prev == null ? 0 : prev.totalNightMinutes();
            int overtime = cur.totalOvertimeMinutes();
            int night = cur.totalNightMinutes();

            if (overtime > OVERTIME_MONTHLY_LIMIT) {
                findings.add(new AnomalyFinding(cur.employeeId(), cur.name(), "OVERTIME_OVER_45H", "HIGH",
                    "残業が月45時間を超えています（" + hours(overtime) + "）。36協定の上限と特別条項の手続きを確認してください。"));
            }
            if (isSurge(prevOvertime, overtime, OVERTIME_SURGE_PERCENT, OVERTIME_SURGE_MIN_INCREASE)) {
                findings.add(new AnomalyFinding(cur.employeeId(), cur.name(), "OVERTIME_SURGE", "MEDIUM",
                    "残業が先月より大幅に増えています（" + hours(prevOvertime) + " → " + hours(overtime)
                        + "）。入力誤りや業務の偏りがないか確認してください。"));
            }
            if (isSurge(prevNight, night, NIGHT_SURGE_PERCENT, NIGHT_SURGE_MIN_INCREASE)) {
                findings.add(new AnomalyFinding(cur.employeeId(), cur.name(), "NIGHT_SURGE", "MEDIUM",
                    "深夜勤務が先月より増えています（" + hours(prevNight) + " → " + hours(night) + "）。"));
            }
            if (nightWorkers >= 2 && night >= NIGHT_CONCENTRATION_MIN
                && night * 100L >= (long) totalNight * NIGHT_CONCENTRATION_PERCENT) {
                findings.add(new AnomalyFinding(cur.employeeId(), cur.name(), "NIGHT_CONCENTRATION", "MEDIUM",
                    "深夜勤務が特定の従業員に偏っています（全体の " + (night * 100L / totalNight) + "%、" + hours(night) + "）。"));
            }
        }

        Map<Long, List<LongWorkday>> longByEmployee = longWorkdays.stream()
            .collect(Collectors.groupingBy(LongWorkday::employeeId, LinkedHashMap::new, Collectors.toList()));
        longByEmployee.forEach((employeeId, days) -> {
            String dates = days.stream()
                .map(d -> d.workDate() + "（" + hours(d.totalMinutes()) + "）")
                .collect(Collectors.joining("、"));
            findings.add(new AnomalyFinding(employeeId, days.get(0).employeeName(), "LONG_WORKDAY",
                days.stream().anyMatch(d -> d.totalMinutes() >= 16 * 60) ? "HIGH" : "MEDIUM",
                "1日12時間以上の勤務があります：" + dates + "。打刻・入力誤りや休息時間を確認してください。"));
        });
        return findings;
    }

    /** 増加率 percent% 以上 かつ 増加量 minIncrease 分以上 */
    private static boolean isSurge(int previous, int current, int percent, int minIncrease) {
        return current - previous >= minIncrease && current * 100L >= previous * (100L + percent);
    }

    static String fallbackSummary(String month, List<AnomalyFinding> findings) {
        if (findings.isEmpty()) {
            return month + " は、ルールベースのチェックで注意が必要な項目は見つかりませんでした。"
                + "念のため勤怠の入力漏れがないか確認してから確定してください。";
        }
        long high = findings.stream().filter(f -> "HIGH".equals(f.severity())).count();
        long employees = findings.stream().map(AnomalyFinding::employeeId).distinct().count();
        return month + " は " + employees + " 名について " + findings.size() + " 件の確認ポイントがあります"
            + (high > 0 ? "（うち重要度「高」が " + high + " 件）" : "")
            + "。下記の内容を確認し、勤怠の入力誤りがないことを確かめてから確定してください。";
    }

    /** 氏名と勤怠時間・異常候補のみを渡す（時給・金額は渡さない） */
    static String buildPrompt(
        String month,
        String previousMonth,
        List<AttendanceSummary> currentSummaries,
        List<AttendanceSummary> previousSummaries,
        List<AnomalyFinding> findings
    ) {
        Map<Long, AttendanceSummary> prevById = previousSummaries.stream()
            .collect(Collectors.toMap(AttendanceSummary::employeeId, Function.identity(), (a, b) -> a));

        StringBuilder sb = new StringBuilder();
        sb.append("あなたは給与計算担当者を支援するアシスタントです。\n")
            .append("以下は ").append(month).append(" の勤怠集計と、システムがルールで抽出した異常候補です。\n")
            .append("月次確定の前に担当者が確認すべきポイントを、日本語で簡潔に（箇条書き5項目以内、全体で400字程度）まとめてください。\n")
            .append("金額の計算や新たな数値の推定は行わず、与えられたデータのみに基づいてください。法的判断は断定しないでください。\n\n")
            .append("## 従業員別勤怠（").append(previousMonth).append(" → ").append(month).append("）\n");
        for (AttendanceSummary cur : currentSummaries) {
            AttendanceSummary prev = prevById.get(cur.employeeId());
            sb.append("- ").append(cur.name())
                .append("：通常 ").append(hours(prev == null ? 0 : prev.totalWorkMinutes())).append(" → ").append(hours(cur.totalWorkMinutes()))
                .append("、残業 ").append(hours(prev == null ? 0 : prev.totalOvertimeMinutes())).append(" → ").append(hours(cur.totalOvertimeMinutes()))
                .append("、深夜 ").append(hours(prev == null ? 0 : prev.totalNightMinutes())).append(" → ").append(hours(cur.totalNightMinutes()))
                .append('\n');
        }
        sb.append("\n## 異常候補\n");
        if (findings.isEmpty()) {
            sb.append("- なし\n");
        }
        for (AnomalyFinding f : findings) {
            sb.append("- [").append(f.severity()).append("] ").append(f.employeeName()).append("：").append(f.message()).append('\n');
        }
        return sb.toString();
    }

    private static String hours(int minutes) {
        return minutes % 60 == 0 ? (minutes / 60) + "時間" : (minutes / 60) + "時間" + (minutes % 60) + "分";
    }
}
