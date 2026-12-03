package com.masen.maaiagent.agent;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

/**
 * 工具结果展示格式化测试（离线）。
 */
class ToolResultFormatterTest {

    @Test
    void shouldFormatJsonStringIntoReadableBullets() {
        // Spring AI 会把工具返回的字符串再 JSON 序列化一次
        String raw = "\"{\\n \\\"province\\\": \\\"江苏\\\",\\n \\\"date\\\": \\\"2025-06-01\\\",\\n"
                + " \\\"unit\\\": \\\"元/MWh\\\",\\n \\\"dataSource\\\": \\\"sample\\\",\\n"
                + " \\\"avgPrice\\\": 361.39,\\n \\\"peakValleySpread\\\": 325.54,\\n"
                + " \\\"curve\\\": [231.49, 249.76, 276.93, 557.03],\\n"
                + " \\\"dataDisclaimer\\\": \\\"样例数据仅用于演示\\\"\\n}\"";

        String formatted = ToolResultFormatter.format("querySpotPrice", raw);

        Assertions.assertTrue(formatted.contains("querySpotPrice"), formatted);
        Assertions.assertTrue(formatted.contains("省份：江苏"), formatted);
        Assertions.assertTrue(formatted.contains("平均电价：361.39 元/MWh"), formatted);
        Assertions.assertFalse(formatted.contains("\\n"), "不应残留转义换行：" + formatted);
        Assertions.assertFalse(formatted.contains("\"{"), "不应残留 JSON 引号包裹：" + formatted);
        Assertions.assertTrue(formatted.contains("样例数据仅用于演示"), "免责说明应保留：" + formatted);
    }

    @Test
    void shouldSummarizeLongArrays() {
        StringBuilder curve = new StringBuilder();
        for (int i = 1; i <= 24; i++) {
            if (i > 1) {
                curve.append(", ");
            }
            curve.append(300 + i);
        }
        String raw = "\"{\\\"curve\\\": [" + curve + "]}\"";

        String formatted = ToolResultFormatter.format("querySpotPrice", raw);

        Assertions.assertTrue(formatted.contains("24 个点"), formatted);
        Assertions.assertFalse(formatted.contains("300, 301"),
                "24 点曲线不应逐项铺开：" + formatted);
    }

    @Test
    void shouldKeepPlainTextAndUnescape() {
        String raw = "\"【月度结算测算】\\n合约电量 10000 MWh，度电均价 418.85 元/MWh\"";

        String formatted = ToolResultFormatter.format("calculateSettlement", raw);

        Assertions.assertTrue(formatted.contains("【月度结算测算】"), formatted);
        Assertions.assertTrue(formatted.contains("度电均价 418.85 元/MWh"), formatted);
        Assertions.assertFalse(formatted.contains("\\n"), formatted);
    }

    @Test
    void shouldHandleEmptyResult() {
        Assertions.assertTrue(ToolResultFormatter.format("doTerminate", "").contains("无内容"));
    }
}
