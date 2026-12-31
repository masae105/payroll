-- reset-schema.sql
-- 既存テーブルをすべて削除
DROP TABLE IF EXISTS audit_logs CASCADE;
DROP TABLE IF EXISTS payroll_months CASCADE;
DROP TABLE IF EXISTS payrolls CASCADE;
DROP TABLE IF EXISTS attendances CASCADE;
DROP TABLE IF EXISTS deduction_rates CASCADE;
DROP TABLE IF EXISTS employees CASCADE;
