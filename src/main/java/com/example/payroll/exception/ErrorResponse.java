package com.example.payroll.exception;

/**
 * 全 API 共通のエラーレスポンス
 */
public record ErrorResponse(
    int status,
    String error,
    String message
) {}
