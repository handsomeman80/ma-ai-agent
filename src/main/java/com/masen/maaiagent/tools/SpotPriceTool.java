package com.masen.maaiagent.tools;

import cn.hutool.core.util.StrUtil;
import cn.hutool.http.HttpUtil;
import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.masen.maaiagent.config.PowerTradeProperties;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 电力现货电价查询工具。
 * <p>
 * 数据来源优先级：配置的行情接口（{@code app.trade.data.spot-price-url}）→ 内置样例数据。
 * 使用样例数据时会明确返回 {@code dataSource=sample} 与免责说明，绝不编造行情。
 */
public class SpotPriceTool {

    private static final String SAMPLE_RESOURCE = "data/sample_spot_price.csv";

    private static final String UNIT = "元/MWh";

    private final PowerTradeProperties properties;

    public SpotPriceTool(PowerTradeProperties properties) {
        this.properties = properties;
    }

    @Tool(name = "querySpotPrice",
            description = "查询指定省份某日的电力现货市场分时出清电价（单位：元/MWh）。"
                    + "返回 24 点电价曲线、均价、峰谷价差与数据来源，用于交易申报与收益测算。")
    public String querySpotPrice(
            @ToolParam(description = "省份，例如：江苏、广东、山东") String province,
            @ToolParam(description = "交易日期，格式 yyyy-MM-dd，例如 2025-06-01") String date,
            @ToolParam(description = "市场类型：dayAhead（日前）或 realTime（实时），默认 dayAhead",
                    required = false) String marketType) {
        String targetProvince = StrUtil.blankToDefault(province, "江苏").trim();
        String targetMarket = StrUtil.blankToDefault(marketType, "dayAhead").trim();
        if (!properties.isRegionSupported(targetProvince)) {
            return "区域不支持：" + targetProvince + "。当前可查询：" + properties.getRegionWhitelist()
                    + "。请向用户说明数据范围限制，不要编造该省电价。";
        }
        try {
            JSONObject remote = queryRemote(targetProvince, date, targetMarket);
            if (remote != null) {
                return JSONUtil.toJsonPrettyStr(remote);
            }
        } catch (Exception e) {
            return buildFromSample(targetProvince, date, targetMarket, "外部行情接口调用失败：" + e.getMessage());
        }
        return buildFromSample(targetProvince, date, targetMarket, null);
    }

    private JSONObject queryRemote(String province, String date, String marketType) {
        String url = properties.getData().getSpotPriceUrl();
        if (StrUtil.isBlank(url)) {
            return null;
        }
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("province", province);
        params.put("date", date);
        params.put("marketType", marketType);
        if (StrUtil.isNotBlank(properties.getData().getApiKey())) {
            params.put("apiKey", properties.getData().getApiKey());
        }
        String response = HttpUtil.get(url, params, 5000);
        JSONObject json = JSONUtil.parseObj(response);
        JSONArray prices = json.getJSONArray("prices");
        if (prices == null || prices.isEmpty()) {
            return null;
        }
        List<Double> curve = new ArrayList<>();
        for (Object price : prices) {
            curve.add(Double.parseDouble(String.valueOf(price)));
        }
        return assemble(province, date, marketType, curve, "api", null);
    }

    private String buildFromSample(String province, String date, String marketType, String note) {
        List<String[]> rows = PowerDataLoader.readCsv(SAMPLE_RESOURCE);
        // 先按 province + date + marketType 精确匹配
        java.util.TreeMap<Integer, Double> curve = new java.util.TreeMap<>();
        String matchedDate = null;
        for (String[] row : rows) {
            if (row.length < 5) {
                continue;
            }
            if (!row[0].trim().equals(province)
                    || !row[2].trim().equalsIgnoreCase(marketType)
                    || (StrUtil.isNotBlank(date) && !row[1].trim().equals(date.trim()))) {
                continue;
            }
            matchedDate = row[1].trim();
            curve.put(Integer.parseInt(row[3].trim()), PowerDataLoader.parseDouble(row[4], 0));
        }
        // 未命中日期时，降级为该省该市场类型的第一个样例日期
        if (curve.isEmpty()) {
            String fallbackDate = null;
            for (String[] row : rows) {
                if (row.length < 5 || !row[0].trim().equals(province)
                        || !row[2].trim().equalsIgnoreCase(marketType)) {
                    continue;
                }
                if (fallbackDate == null) {
                    fallbackDate = row[1].trim();
                }
                if (row[1].trim().equals(fallbackDate)) {
                    curve.put(Integer.parseInt(row[3].trim()), PowerDataLoader.parseDouble(row[4], 0));
                }
            }
            matchedDate = fallbackDate;
            note = StrUtil.isBlank(note)
                    ? "请求日期无样例数据，已返回同省同市场类型的样例日期 " + fallbackDate
                    : note + "；并已退回样例日期 " + fallbackDate;
        }
        if (curve.isEmpty()) {
            return "未找到 " + province + " " + date + " " + marketType + " 的电价数据，请告知用户数据缺失，不要编造。";
        }
        return JSONUtil.toJsonPrettyStr(assemble(province, matchedDate, marketType,
                new ArrayList<>(curve.values()), "sample", note));
    }

    private JSONObject assemble(String province, String date, String marketType,
                                List<Double> prices, String dataSource, String note) {
        double avg = prices.stream().mapToDouble(Double::doubleValue).average().orElse(0);
        double max = prices.stream().mapToDouble(Double::doubleValue).max().orElse(0);
        double min = prices.stream().mapToDouble(Double::doubleValue).min().orElse(0);

        JSONObject result = new JSONObject();
        result.set("province", province);
        result.set("date", date);
        result.set("marketType", marketType);
        result.set("unit", UNIT);
        result.set("dataSource", dataSource);
        result.set("avgPrice", PowerDataLoader.round(avg));
        result.set("maxPrice", PowerDataLoader.round(max));
        result.set("minPrice", PowerDataLoader.round(min));
        result.set("peakValleySpread", PowerDataLoader.round(max - min));
        result.set("curve", prices);
        if (StrUtil.isNotBlank(note)) {
            result.set("note", note);
        }
        if ("sample".equals(dataSource)) {
            result.set("dataDisclaimer", "样例数据仅用于功能演示，不可作为交易依据；请以电力交易中心披露数据为准。");
        }
        return result;
    }
}
