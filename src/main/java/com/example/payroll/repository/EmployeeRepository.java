package com.example.payroll.repository;

import com.example.payroll.dto.EmployeeDTO;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

@Repository
public class EmployeeRepository {

    private final JdbcClient jdbcClient;

    public EmployeeRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    /**
     * すべての従業員を取得
     */
    public List<EmployeeDTO> findAll() {
        String sql = """
            SELECT id, name, base_hourly_wage
            FROM employees
            ORDER BY id
            """;

        return jdbcClient.sql(sql)
            .query(EmployeeDTO.class)
            .list();
    }

    public EmployeeDTO insert(String name, BigDecimal hourlyWage) {
        String sql = """
            INSERT INTO employees (name, base_hourly_wage)
            VALUES (?, ?)
            RETURNING id, name, base_hourly_wage
            """;

        return jdbcClient.sql(sql)
            .param(name)
            .param(hourlyWage)
            .query(EmployeeDTO.class)
            .single();
    }

    /**
     * 従業員を更新（該当 id がない場合は empty）
     */
    public Optional<EmployeeDTO> update(Long id, String name, BigDecimal hourlyWage) {
        String sql = """
            UPDATE employees
            SET name = ?, base_hourly_wage = ?
            WHERE id = ?
            RETURNING id, name, base_hourly_wage
            """;

        return jdbcClient.sql(sql)
            .param(name)
            .param(hourlyWage)
            .param(id)
            .query(EmployeeDTO.class)
            .optional();
    }

    /**
     * ID で従業員を取得
     */
    public EmployeeDTO findById(Long id) {
        String sql = """
            SELECT id, name, base_hourly_wage
            FROM employees
            WHERE id = ?
            """;

        return jdbcClient.sql(sql)
            .param(id)
            .query(EmployeeDTO.class)
            .optional()
            .orElse(null);
    }
}
