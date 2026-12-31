INSERT INTO employees (name, base_hourly_wage) VALUES
    ('山田 太郎', 1500.00),
    ('佐藤 花子', 1800.00)
ON CONFLICT (name) DO NOTHING;

INSERT INTO attendances (employee_id, work_date, work_minutes, overtime_minutes, night_minutes) VALUES
    (1, '2026-12-01', 480, 60, 0),
    (1, '2026-12-02', 480, 90, 30),
    (1, '2026-12-03', 480, 0, 0),
    (1, '2026-12-04', 420, 0, 0),
    (1, '2026-12-05', 480, 0, 0),
    (2, '2026-12-01', 420, 0, 0),
    (2, '2026-12-02', 480, 60, 30),
    (2, '2026-12-03', 480, 0, 0),
    (2, '2026-12-04', 480, 90, 0),
    (2, '2026-12-05', 480, 0, 60)
ON CONFLICT (employee_id, work_date) DO NOTHING;

INSERT INTO deduction_rates (item_name, rate, effective_from, effective_to) VALUES
    ('健康保険', 4.5, '2026-01-01', NULL),
    ('厚生年金', 9.0, '2026-01-01', NULL),
    ('雇用保険', 0.6, '2026-01-01', NULL),
    ('所得税', 2.5, '2026-01-01', NULL)
ON CONFLICT (item_name) DO NOTHING;