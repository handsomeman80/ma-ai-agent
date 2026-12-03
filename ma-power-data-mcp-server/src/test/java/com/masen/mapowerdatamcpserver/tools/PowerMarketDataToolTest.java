package com.masen.mapowerdatamcpserver.tools;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

/**
 * 电力市场数据 MCP 工具测试（读取内置样例数据，离线可跑）。
 */
class PowerMarketDataToolTest {

    private final PowerMarketDataTool tool = new PowerMarketDataTool();

    @Test
    void querySpotPrice() {
        String result = tool.querySpotPrice("江苏", "2025-06-01", "dayAhead");
        Assertions.assertNotNull(result);
        Assertions.assertTrue(result.contains("\"dataType\": \"spotPrice\""), result);
        Assertions.assertTrue(result.contains("\"province\": \"江苏\""), result);
        Assertions.assertTrue(result.contains("\"dataSource\": \"sample\""), result);
        Assertions.assertTrue(result.contains("\"curve\""), result);
        Assertions.assertTrue(result.contains("\"peakValleySpread\""), result);
    }

    @Test
    void queryLoadForecast() {
        String result = tool.queryLoadForecast("广东", "2025-06-01");
        Assertions.assertTrue(result.contains("\"dataType\": \"loadForecast\""), result);
        Assertions.assertTrue(result.contains("\"loadCurve\""), result);
        Assertions.assertTrue(result.contains("\"windCurve\""), result);
        Assertions.assertTrue(result.contains("\"solarCurve\""), result);
    }

    @Test
    void queryGreenCertificate() {
        String result = tool.queryGreenCertificate("江苏", "2025-06");
        Assertions.assertTrue(result.contains("\"dataType\": \"greenCertificate\""), result);
        Assertions.assertTrue(result.contains("\"greenCertPriceLow\""), result);
        Assertions.assertTrue(result.contains("\"quotaCompletionRate\""), result);
    }

    @Test
    void unknownProvinceReturnsError() {
        String result = tool.querySpotPrice("西藏", "2025-06-01", "dayAhead");
        Assertions.assertTrue(result.contains("\"error\""), result);
        Assertions.assertTrue(result.contains("请勿编造"), result);
    }
}
