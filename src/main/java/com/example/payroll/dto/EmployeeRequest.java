package com.example.payroll.dto;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record EmployeeRequest(
    @NotBlank(message = "氏名は必須です。")
    @Size(max = 100, message = "氏名は100文字以内で入力してください。")
    String name,

    @NotNull(message = "時給は必須です。")
    @Min(value = 1, message = "時給は1以上の値を指定してください。")
    @Max(value = 100000, message = "時給は100000以下の値を指定してください。")
    // DB は小数第2位まで。それ以下が暗黙に丸められないようにする
    @Digits(integer = 6, fraction = 2, message = "時給は小数第2位までで入力してください。")
    BigDecimal hourlyWage
) {}
