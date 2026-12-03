package com.masen.mapowerdatamcpserver.tools;

import cn.hutool.core.io.IoUtil;
import cn.hutool.core.io.resource.ClassPathResource;
import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;

/**
 * 电力市场数据 MCP 工具。
 * <p>
 * 通过 MCP 协议向主应用（或任意 MCP 客户端）提供电力市场数据能力：
 * 现货电价、负荷预测、绿证与消纳责任权重。
 * <p>
 * 数据来源：内置样例数据（{@code data/*.csv}），返回结果中会明确标注 {@code dataSource=sample}，
 * 生产环境可替换为真实数据源（交易中心接口 / 内部数据中台）。
 */
@Service
public class PowerMarketDataTool {

    private static final String SPOT_PRICE_CSV = "data/sample_spot_price.csv";

    private static final String LOAD_FORECAST_CSV = "data/sample_load_forecast.csv";

    private static final String GREEN_POWER_CSV = "data/sample_green_power.csv";

    private static final String DISCLAIMER = "样例数据仅用于功能演示，不可作为交易依据；请以电力交易中心披露数据为准。";

    @Tool(name = "querySpotPrice",
            description = "查询指定省份某日的电力现货出清电价（元/MWh），返回 24 点曲线、均价与峰谷价差。")
    public String querySpotPrice(
            @ToolParam(description = "省份，例如：江苏、广东、山东") String province,
            @ToolParam(description = "日期，格式 yyyy-MM-dd") String date,
            @ToolParam(description = "市场类型：dayAhead（日前）或 realTime（实时）", required = false) String marketType) {
        String targetProvince = StrUtil.blankToDefault(province, "江苏").trim();
        String targetMarket = StrUtil.blankToDefault(marketType, "dayAhead").trim();
        List<String[]> rows = readCsv(SPOT_PRICE_CSV);
        TreeMap<Integer, Double> curve = new TreeMap<>();
        String matchedDate = null;
        for (String[] row : rows) {
            if (row.length < 5 || !row[0].trim().equals(targetProvince)
                    || !row[2].trim().equalsIgnoreCase(targetMarket)
                    || (StrUtil.isNotBlank(date) && !row[1].trim().equals(date.trim()))) {
                continue;
            }
            matchedDate = row[1].trim();
            curve.put(Integer.parseInt(row[3].trim()), parseDouble(row[4]));
        }
        if (curve.isEmpty()) {
            return error("未找到 " + targetProvince + " " + StrUtil.blankToDefault(date, "") + " " + targetMarket
                    + " 的现货电价数据");
        }
        List<Double> prices = new ArrayList<>(curve.values());
        double avg = prices.stream().mapToDouble(Double::doubleValue).average().orElse(0);
        double max = prices.stream().mapToDouble(Double::doubleValue).max().orElse(0);
        double min = prices.stream().mapToDouble(Double::doubleValue).min().orElse(0);
        JSONObject result = buildBase("spotPrice", targetProvince);
        result.set("date", matchedDate);
        result.set("marketType", targetMarket);
        result.set("unit", "元/MWh");
        result.set("avgPrice", round(avg));
        result.set("maxPrice", round(max));
        result.set("minPrice", round(min));
        result.set("peakValleySpread", round(max - min));
        result.set("curve", prices);
        return JSONUtil.toJsonPrettyStr(result);
    }

    @Tool(name = "queryLoadForecast",
            description = "查询指定省份某日的负荷预测与风电、光伏出力预测（MW），返回 24 点曲线与峰谷差。")
    public String queryLoadForecast(
            @ToolParam(description = "省份，例如：江苏、广东") String province,
            @ToolParam(description = "日期，格式 yyyy-MM-dd") String date) {
        String targetProvince = StrUtil.blankToDefault(province, "江苏").trim();
        List<String[]> rows = readCsv(LOAD_FORECAST_CSV);
        TreeMap<Integer, double[]> curve = new TreeMap<>();
        String matchedDate = null;
        for (String[] row : rows) {
            if (row.length < 6 || !row[0].trim().equals(targetProvince)
                    || (StrUtil.isNotBlank(date) && !row[1].trim().equals(date.trim()))) {
                continue;
            }
            matchedDate = row[1].trim();
            curve.put(Integer.parseInt(row[2].trim()),
                    new double[]{parseDouble(row[3]), parseDouble(row[4]), parseDouble(row[5])});
        }
        if (curve.isEmpty()) {
            return error("未找到 " + targetProvince + " " + StrUtil.blankToDefault(date, "") + " 的负荷预测数据");
        }
        List<Double> loadCurve = new ArrayList<>();
        List<Double> windCurve = new ArrayList<>();
        List<Double> solarCurve = new ArrayList<>();
        double maxLoad = -Double.MAX_VALUE;
        double minLoad = Double.MAX_VALUE;
        int maxHour = 0;
        int minHour = 0;
        for (var entry : curve.entrySet()) {
            double load = entry.getValue()[0];
            loadCurve.add(round(load));
            windCurve.add(round(entry.getValue()[1]));
            solarCurve.add(round(entry.getValue()[2]));
            if (load > maxLoad) {
                maxLoad = load;
                maxHour = entry.getKey();
            }
            if (load < minLoad) {
                minLoad = load;
                minHour = entry.getKey();
            }
        }
        JSONObject result = buildBase("loadForecast", targetProvince);
        result.set("date", matchedDate);
        result.set("unit", "MW");
        result.set("maxLoad", round(maxLoad));
        result.set("maxLoadHour", maxHour);
        result.set("minLoad", round(minLoad));
        result.set("minLoadHour", minHour);
        result.set("peakValleyDiff", round(maxLoad - minLoad));
        result.set("loadCurve", loadCurve);
        result.set("windCurve", windCurve);
        result.set("solarCurve", solarCurve);
        return JSONUtil.toJsonPrettyStr(result);
    }

    @Tool(name = "queryGreenCertificate",
            description = "查询指定省份某月的绿电成交均价、绿证价格区间与可再生能源消纳责任权重完成度。")
    public String queryGreenCertificate(
            @ToolParam(description = "省份，例如：江苏") String province,
            @ToolParam(description = "月份，格式 yyyy-MM") String month) {
        String targetProvince = StrUtil.blankToDefault(province, "江苏").trim();
        List<String[]> rows = readCsv(GREEN_POWER_CSV);
        for (String[] row : rows) {
            if (row.length < 6 || !row[0].trim().equals(targetProvince)) {
                continue;
            }
            if (StrUtil.isNotBlank(month) && !row[1].trim().equals(month.trim())) {
                continue;
            }
            JSONObject result = buildBase("greenCertificate", targetProvince);
            result.set("month", row[1].trim());
            result.set("greenPowerPrice", parseDouble(row[2]));
            result.set("greenCertPriceLow", parseDouble(row[3]));
            result.set("greenCertPriceHigh", parseDouble(row[4]));
            result.set("quotaCompletionRate", parseDouble(row[5]));
            result.set("gapToQuota", round(Math.max(0, 100 - parseDouble(row[5]))));
            result.set("unit", "元/MWh（绿电）、元/张（绿证，1 张 = 1000 kWh）");
            return JSONUtil.toJsonPrettyStr(result);
        }
        return error("未找到 " + targetProvince + " " + StrUtil.blankToDefault(month, "") + " 的绿电绿证数据");
    }

    private JSONObject buildBase(String dataType, String province) {
        JSONObject result = new JSONObject();
        result.set("dataType", dataType);
        result.set("province", province);
        result.set("dataSource", "sample");
        result.set("dataDisclaimer", DISCLAIMER);
        return result;
    }

    private String error(String message) {
        JSONObject result = new JSONObject();
        result.set("error", message + "，请勿编造数据");
        result.set("dataSource", "none");
        return JSONUtil.toJsonPrettyStr(result);
    }

    private List<String[]> readCsv(String classpath) {
        ClassPathResource resource = new ClassPathResource(classpath);
        String content = IoUtil.read(resource.getStream(), StandardCharsets.UTF_8);
        List<String[]> rows = new ArrayList<>();
        boolean firstRow = true;
        for (String line : content.split("\\R")) {
            String trimmed = line.trim();
            if (trimmed.isEmpty() || trimmed.startsWith("#")) {
                continue;
            }
            if (firstRow) {
                firstRow = false;
                continue;
            }
            rows.add(trimmed.split(","));
        }
        return rows;
    }

    private double parseDouble(String value) {
        try {
            return Double.parseDouble(value.trim());
        } catch (Exception e) {
            return 0;
        }
    }

    private double round(double value) {
        return Math.round(value * 100.0) / 100.0;
    }
}
