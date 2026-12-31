package com.example.payroll;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.boot.test.context.SpringBootTest;

// 実DBに接続し、起動時に全テーブルを作り直すため、明示的に指定した場合のみ実行する
@EnabledIfEnvironmentVariable(named = "PAYROLL_DB_TESTS", matches = "true")
@SpringBootTest
class PayrollApplicationTests {

	@Test
	void contextLoads() {
	}

}
