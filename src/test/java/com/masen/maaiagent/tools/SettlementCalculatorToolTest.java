package com.masen.maaiagent.tools;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

/**
 * 结算测算工具测试（纯计算，离线可跑）。
 */
class SettlementCalculatorToolTest {

    private final SettlementCalculatorTool tool = new SettlementCalculatorTool();

    @Test
    void zeroDeviation() {
        String result = tool.calculateSettlement(10000, 420, 400, 10000, 5, 1000);
        Assertions.assertTrue(result.contains("偏差 +0.00 MWh"), result);
        Assertions.assertTrue(result.contains("月度总电费：4200000.00 元"), result);
        Assertions.assertTrue(result.contains("度电均价：420.00 元/MWh"), result);
        Assertions.assertTrue(result.contains("未产生偏差考核费用"), result);
    }

    @Test
    void positiveDeviationWithinTolerance() {
        // 偏差 +200 MWh = +2%，免考核区间 ±5%（±500 MWh），不产生考核费用
        String result = tool.calculateSettlement(10000, 420, 400, 10200, 5, 1000);
        Assertions.assertTrue(result.contains("偏差 +200.00 MWh（+2.00%）"), result);
        Assertions.assertTrue(result.contains("考核电量 0.00 MWh"), result);
        Assertions.assertTrue(result.contains("月度总电费：4280000.00 元"), result);
        Assertions.assertTrue(result.contains("度电均价：419.61 元/MWh"), result);
        Assertions.assertTrue(result.contains("未产生偏差考核费用"), result);
    }

    @Test
    void negativeDeviationBeyondTolerance() {
        // 偏差 -2000 MWh = -20%，超出 ±5%（±500 MWh）的部分 1500 MWh 需考核
        String result = tool.calculateSettlement(10000, 420, 400, 8000, 5, 1000);
        Assertions.assertTrue(result.contains("偏差 -2000.00 MWh（-20.00%）"), result);
        Assertions.assertTrue(result.contains("考核电量 1500.00 MWh"), result);
        Assertions.assertTrue(result.contains("考核金额 1500000.00 元"), result);
        // 4200000 + (-2000 * 400) + 1500000 = 4900000
        Assertions.assertTrue(result.contains("月度总电费：4900000.00 元"), result);
        Assertions.assertTrue(result.contains("度电均价：612.50 元/MWh"), result);
        Assertions.assertTrue(result.contains("风险提示"), result);
    }

    @Test
    void invalidArguments() {
        String result = tool.calculateSettlement(0, 420, 400, 8000, 5, 1000);
        Assertions.assertTrue(result.contains("参数不合法"), result);
    }
}
