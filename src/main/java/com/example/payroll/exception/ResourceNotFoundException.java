package com.example.payroll.exception;

/**
 * 指定されたデータが存在しない（404）
 */
public class ResourceNotFoundException extends RuntimeException {

    public ResourceNotFoundException(String message) {
        super(message);
    }
}
