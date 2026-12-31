package com.example.payroll.dto;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;

public record AttendanceRequest(
    @NotNull(message = "従業員IDは必須です。")
    Long employeeId,

    @NotNull(message = "勤務日は必須です。")
    LocalDate workDate,

    @Min(value = 0, message = "通常勤務分は0以上の値を指定してください。")
    @Max(value = 1440, message = "通常勤務分は1440以下の値を指定してください。")
    Integer workMinutes,

    @Min(value = 0, message = "残業分は0以上の値を指定してください。")
    @Max(value = 1440, message = "残業分は1440以下の値を指定してください。")
    Integer overtimeMinutes,

    @Min(value = 0, message = "深夜勤務分は0以上の値を指定してください。")
    @Max(value = 1440, message = "深夜勤務分は1440以下の値を指定してください。")
    Integer nightMinutes
) {
    // 深夜分は通常・残業と重なる時間のため合計に含めない
    @AssertTrue(message = "通常勤務分と残業分の合計は1440分以内にしてください。")
    public boolean isDailyTotalValid() {
        return workMinutes == null || overtimeMinutes == null
            || (long) workMinutes + overtimeMinutes <= 1440;
    }
}
