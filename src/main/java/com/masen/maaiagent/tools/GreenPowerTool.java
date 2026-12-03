package com.masen.maaiagent.tools;

import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;

import java.util.List;

/**
 * 绿电与绿证行情查询工具（样例数据驱动）。
 */
public class GreenPowerTool {

    private static final String SAMPLE_RESOURCE = "data/sample_green_power.csv";

    @Tool(name = "queryGreenPower",
            description = "查询指定省份某月的绿电成交均价、绿证价格区间与可再生能源消纳责任权重完成度，"
                    + "用于测算绿电采购成本与绿证补足成本。")
    public String queryGreenPower(
            @ToolParam(description = "省份，例如：江苏") String province,
            @ToolParam(description = "月份，格式 yyyy-MM，例如 2025-06") String month) {
        String targetProvince = StrUtil.blankToDefault(province, "江苏").trim();
        List<String[]> rows = PowerDataLoader.readCsv(SAMPLE_RESOURCE);
        String[] matched = null;
        for (String[] row : rows) {
            // province,month,greenPowerPrice,greenCertLow,greenCertHigh,quotaCompletionRate
            if (row.length < 6 || !row[0].trim().equals(targetProvince)) {
                continue;
            }
            if (StrUtil.isBlank(month) || row[1].trim().equals(month.trim())) {
                matched = row;
                break;
            }
        }
        if (matched == null) {
            return "未找到 " + targetProvince + " " + StrUtil.blankToDefault(month, "") + " 的绿电绿证数据，"
                    + "请告知用户数据缺失，不要编造价格。";
        }
        double greenPowerPrice = PowerDataLoader.parseDouble(matched[2], 0);
        double certLow = PowerDataLoader.parseDouble(matched[3], 0);
        double certHigh = PowerDataLoader.parseDouble(matched[4], 0);
        double quota = PowerDataLoader.parseDouble(matched[5], 0);

        JSONObject result = new JSONObject();
        result.set("province", matched[0].trim());
        result.set("month", matched[1].trim());
        result.set("greenPowerPrice", greenPowerPrice);
        result.set("greenCertPriceLow", certLow);
        result.set("greenCertPriceHigh", certHigh);
        result.set("quotaCompletionRate", quota);
        result.set("priceUnit", "元/MWh（绿电）、元/张（绿证，1 张 = 1000 kWh）");
        result.set("dataSource", "sample");
        result.set("gapToQuota", PowerDataLoader.round(Math.max(0, 100 - quota)));
        result.set("dataDisclaimer", "样例数据仅用于功能演示，不可作为交易依据；请以电力交易中心与绿证核发机构披露为准。");
        return JSONUtil.toJsonPrettyStr(result);
    }
}
