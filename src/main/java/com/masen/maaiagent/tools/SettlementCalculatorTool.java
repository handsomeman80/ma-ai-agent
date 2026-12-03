package com.masen.maaiagent.tools;

import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;

/**
 * 电力交易结算测算工具（纯计算，不依赖外部数据源，结果可复算）。
 * <p>
 * 结算口径：月度电费 = 中长期合约电费 + 偏差电量按现货均价结算 + 超免考核区间的偏差考核金额。
 */
public class SettlementCalculatorTool {

    @Tool(name = "calculateSettlement",
            description = "测算月度电费构成：中长期合约电费、偏差电量现货结算、偏差考核金额、月度总电费与度电均价"
                    + "（同时给出 元/MWh 与 元/kWh），用于评估交易策略收益与偏差风险。")
    public String calculateSettlement(
            @ToolParam(description = "中长期合约电量（MWh）") double contractVolumeMwh,
            @ToolParam(description = "中长期合约加权均价（元/MWh）") double contractPrice,
            @ToolParam(description = "现货市场月度加权均价（元/MWh）") double spotAveragePrice,
            @ToolParam(description = "月度实际用电量（MWh）") double actualVolumeMwh,
            @ToolParam(description = "偏差免考核区间，按百分比填写，例如 5 表示 ±5%") double deviationTolerancePercent,
            @ToolParam(description = "超出免考核区间部分的考核单价（元/MWh），无考核填 0") double penaltyPrice) {
        if (contractVolumeMwh <= 0 || actualVolumeMwh <= 0) {
            return "参数不合法：合约电量与实际用电量必须大于 0。请先向用户确认数据。";
        }
        double contractAmount = contractVolumeMwh * contractPrice;
        double deviation = actualVolumeMwh - contractVolumeMwh;
        double deviationRate = deviation / contractVolumeMwh;
        double toleranceQuantity = contractVolumeMwh * deviationTolerancePercent / 100.0;
        double penalizedQuantity = Math.max(0, Math.abs(deviation) - toleranceQuantity);
        double penaltyAmount = penalizedQuantity * Math.max(penaltyPrice, 0);
        double spotAmount = deviation * spotAveragePrice;
        double totalAmount = contractAmount + spotAmount + penaltyAmount;
        double averagePrice = totalAmount / actualVolumeMwh;

        StringBuilder builder = new StringBuilder();
        builder.append("【月度结算测算】\n");
        builder.append(String.format("合约电量 %.2f MWh × %.2f 元/MWh = %.2f 元%n",
                contractVolumeMwh, contractPrice, contractAmount));
        builder.append(String.format("实际用电量 %.2f MWh，偏差 %+.2f MWh（%+.2f%%）%n",
                actualVolumeMwh, deviation, deviationRate * 100));
        builder.append(String.format("免考核区间 ±%.2f%%（±%.2f MWh），考核电量 %.2f MWh，考核金额 %.2f 元%n",
                deviationTolerancePercent, toleranceQuantity, penalizedQuantity, penaltyAmount));
        builder.append(String.format("偏差电量按现货均价 %.2f 元/MWh 结算：%+.2f 元%n",
                spotAveragePrice, spotAmount));
        builder.append(String.format("月度总电费：%.2f 元%n", totalAmount));
        builder.append(String.format("度电均价：%.2f 元/MWh（%.4f 元/kWh）%n", averagePrice, averagePrice / 1000));
        if (penalizedQuantity > 0) {
            builder.append(String.format("风险提示：偏差超出免考核区间 %.2f MWh，已产生考核费用，"
                    + "建议提高负荷预测精度或通过月内交易调整持仓。%n", penalizedQuantity));
        } else {
            builder.append("结论：偏差在免考核区间内，未产生偏差考核费用。\n");
        }
        return builder.toString();
    }
}
