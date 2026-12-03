package com.masen.maaiagent.app;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.ai.util.json.schema.JsonSchemaGenerator;

/**
 * 结构化输出 Schema 生成测试（离线）。
 * <p>
 * 背景：springdoc 升级到 2.8.13 时把 swagger-annotations 从 2.2.25 提升到 2.2.36，
 * 而 Spring AI 的结构化输出（{@code ChatClient.entity()}）依赖 victools + swagger 注解生成 JSON Schema。
 * 该用例用于确认依赖升级后 Schema 生成仍然正常（防止 NoSuchMethodError / NoClassDefFoundError）。
 */
class PowerKbReportSchemaTest {

    @Test
    void generateSchemaForPowerKbReport() {
        String schema = JsonSchemaGenerator.generateForType(PowerKbApp.PowerKbReport.class);

        Assertions.assertNotNull(schema);
        Assertions.assertTrue(schema.contains("title"), schema);
        Assertions.assertTrue(schema.contains("conclusion"), schema);
        Assertions.assertTrue(schema.contains("keyPoints"), schema);
        Assertions.assertTrue(schema.contains("references"), schema);
        Assertions.assertTrue(schema.contains("disclaimer"), schema);
    }
}
