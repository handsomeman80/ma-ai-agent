package com.masen.maaiagent.tools;

import com.masen.maaiagent.config.PowerTradeProperties;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

/**
 * 现货电价工具测试（读取内置样例数据，离线可跑）。
 */
class SpotPriceToolTest {

    private final SpotPriceTool tool = new SpotPriceTool(new PowerTradeProperties());

    @Test
    void querySamplePriceCurve() {
        String result = tool.querySpotPrice("江苏", "2025-06-01", "dayAhead");
        Assertions.assertNotNull(result);
        Assertions.assertTrue(result.contains("\"dataSource\": \"sample\""), result);
        Assertions.assertTrue(result.contains("\"province\": \"江苏\""), result);
        Assertions.assertTrue(result.contains("\"unit\": \"元/MWh\""), result);
        Assertions.assertTrue(result.contains("\"avgPrice\""), result);
        Assertions.assertTrue(result.contains("\"peakValleySpread\""), result);
        // 24 点曲线
        Assertions.assertTrue(result.contains("\"curve\""), result);
        Assertions.assertTrue(result.contains("样例数据仅用于功能演示"), result);
    }

    @Test
    void unsupportedRegionIsRejected() {
        String result = tool.querySpotPrice("西藏", "2025-06-01", "dayAhead");
        Assertions.assertTrue(result.contains("区域不支持"), result);
        Assertions.assertTrue(result.contains("不要编造"), result);
    }

    @Test
    void unknownDateFallsBackToSampleDate() {
        String result = tool.querySpotPrice("江苏", "2030-01-01", "realTime");
        Assertions.assertTrue(result.contains("\"note\""), result);
        Assertions.assertTrue(result.contains("2025-06-01"), result);
    }

    @Test
    void contractPositionAnalysis() {
        ContractPositionTool positionTool = new ContractPositionTool();
        String underCovered = positionTool.analyzeContractPosition("江苏", "2025-06", 8500, 420, 10000);
        Assertions.assertTrue(underCovered.contains("合约覆盖率：85.00%"), underCovered);
        Assertions.assertTrue(underCovered.contains("合约欠配"), underCovered);

        String overCovered = positionTool.analyzeContractPosition("江苏", "2025-06", 11000, 420, 10000);
        Assertions.assertTrue(overCovered.contains("合约超配"), overCovered);

        String balanced = positionTool.analyzeContractPosition("江苏", "2025-06", 9800, 420, 10000);
        Assertions.assertTrue(balanced.contains("合理区间"), balanced);
    }
}
