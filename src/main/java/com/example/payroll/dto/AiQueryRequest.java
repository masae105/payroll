package com.example.payroll.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * 自然言語での照会リクエスト。
 *
 * @param month    対象月（任意、YYYY-MM）。未指定時は最新の計算済み月、なければ当月
 * @param question 質問文（必須、500文字以内）
 */
public record AiQueryRequest(
    @Pattern(regexp = "^\\d{4}-(0[1-9]|1[0-2])$", message = "対象月は YYYY-MM 形式で指定してください。")
    String month,

    @NotBlank(message = "質問を入力してください。")
    @Size(max = 500, message = "質問は500文字以内で入力してください。")
    String question
) {}
