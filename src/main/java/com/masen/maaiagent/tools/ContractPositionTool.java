package com.masen.maaiagent.tools;

import cn.hutool.core.util.StrUtil;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;

/**
 * 中长期合约持仓分析工具（纯计算，不依赖外部数据源）。
 */
public class ContractPositionTool {

    @Tool(name = "analyzeContractPosition",
            description = "评估中长期合约持仓与预测用电量的匹配度：返回合约覆盖率、缺口电量、现货敞口与建议调整方向。")
    public String analyzeContractPosition(
            @ToolParam(description = "省份，例如：江苏") String province,
            @ToolParam(description = "交易月份，格式 yyyy-MM，例如 2025-06") String month,
            @ToolParam(description = "已签订的中长期合约电量（MWh）") double contractVolumeMwh,
            @ToolParam(description = "合约加权均价（元/MWh）") double contractPrice,
            @ToolParam(description = "预测月度用电量（MWh）") double forecastLoadMwh) {
        if (contractVolumeMwh <= 0 || forecastLoadMwh <= 0) {
            return "参数不合法：合约电量和预测用电量必须大于 0。请向用户确认数据后重试。";
        }
        double coverage = contractVolumeMwh / forecastLoadMwh;
        double gap = forecastLoadMwh - contractVolumeMwh;
        double spotExposureRate = gap / forecastLoadMwh;

        StringBuilder builder = new StringBuilder();
        builder.append("【中长期合约持仓分析】\n");
        builder.append(String.format("区域/月份：%s / %s%n", StrUtil.blankToDefault(province, "未指定"),
                StrUtil.blankToDefault(month, "未指定")));
        builder.append(String.format("合约电量：%.2f MWh，合约均价：%.2f 元/MWh，合约电费：%.2f 元%n",
                contractVolumeMwh, contractPrice, contractVolumeMwh * contractPrice));
        builder.append(String.format("预测用电量：%.2f MWh%n", forecastLoadMwh));
        builder.append(String.format("合约覆盖率：%.2f%%（1.0 表示完全覆盖）%n", coverage * 100));
        builder.append(String.format("持仓缺口：%.2f MWh（%+.2f%%）%n", gap, spotExposureRate * 100));
        builder.append(String.format("现货敞口：%.2f MWh，需在现货市场按分时价格结算%n", Math.abs(gap)));
        if (coverage > 1.05) {
            builder.append("判断：合约超配，超发电量将在现货市场按实时价格卖出，存在低价风险；")
                    .append("建议通过合同转让市场减持或在现货高价时段对冲。");
        } else if (coverage < 0.9) {
            builder.append("判断：合约欠配，缺口电量将暴露在现货价格波动中；")
                    .append("建议在月内交易窗口补充合约，或提前锁定现货高价时段电量。");
        } else {
            builder.append("判断：合约覆盖率处于合理区间（90%~105%），偏差风险可控。");
        }
        return builder.toString();
    }
}
