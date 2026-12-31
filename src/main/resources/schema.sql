CREATE TABLE IF NOT EXISTS employees (
    id BIGSERIAL PRIMARY KEY,
    name VARCHAR(100) NOT NULL UNIQUE,
    base_hourly_wage NUMERIC(10, 2) NOT NULL
);

CREATE TABLE IF NOT EXISTS attendances (
    id BIGSERIAL PRIMARY KEY,
    employee_id BIGINT NOT NULL REFERENCES employees(id),
    work_date DATE NOT NULL,
    work_minutes INT NOT NULL DEFAULT 0,
    overtime_minutes INT NOT NULL DEFAULT 0,
    night_minutes INT NOT NULL DEFAULT 0,
    UNIQUE (employee_id, work_date)
);

CREATE TABLE IF NOT EXISTS deduction_rates (
    id BIGSERIAL PRIMARY KEY,
    item_name VARCHAR(100) NOT NULL UNIQUE,
    rate NUMERIC(5, 2) NOT NULL,
    effective_from DATE NOT NULL,
    effective_to DATE
);

CREATE TABLE IF NOT EXISTS audit_logs (
    id BIGSERIAL PRIMARY KEY,
    action VARCHAR(50) NOT NULL,
    target_type VARCHAR(50) NOT NULL,
    target_id VARCHAR(100),
    summary TEXT NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS payroll_months (
    month VARCHAR(7) PRIMARY KEY,
    status VARCHAR(20) NOT NULL DEFAULT 'DRAFT',
    confirmed_at TIMESTAMP
);

CREATE TABLE IF NOT EXISTS payrolls (
    id BIGSERIAL PRIMARY KEY,
    employee_id BIGINT NOT NULL REFERENCES employees(id),
    target_month VARCHAR(7) NOT NULL,
    gross_pay NUMERIC(12, 2) NOT NULL,
    total_deduction NUMERIC(12, 2) NOT NULL,
    net_pay NUMERIC(12, 2) NOT NULL,
    calculated_at TIMESTAMP NOT NULL,
    base_hourly_wage NUMERIC(10, 2), -- 計算時点の時給（確定済み月の明細で使用）
    UNIQUE (employee_id, target_month)
);

ALTER TABLE payrolls ADD COLUMN IF NOT EXISTS base_hourly_wage NUMERIC(10, 2);