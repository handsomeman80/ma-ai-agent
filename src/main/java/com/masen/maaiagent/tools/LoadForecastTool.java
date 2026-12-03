package com.masen.maaiagent.tools;

import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.masen.maaiagent.config.PowerTradeProperties;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;

import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;

/**
 * 负荷与新能源出力预测查询工具（样例数据驱动，接口可配置）。
 */
public class LoadForecastTool {

    private static final String SAMPLE_RESOURCE = "data/sample_load_forecast.csv";

    private final PowerTradeProperties properties;

    public LoadForecastTool(PowerTradeProperties properties) {
        this.properties = properties;
    }

    @Tool(name = "queryLoadForecast",
            description = "查询指定省份某日的负荷预测与新能源出力预测（风电、光伏），"
                    + "返回 24 点曲线、最大/最小负荷、峰谷差与净负荷峰值，用于申报电量测算。")
    public String queryLoadForecast(
            @ToolParam(description = "省份，例如：江苏、广东、山东") String province,
            @ToolParam(description = "日期，格式 yyyy-MM-dd，例如 2025-06-01") String date) {
        String targetProvince = StrUtil.blankToDefault(province, "江苏").trim();
        if (!properties.isRegionSupported(targetProvince)) {
            return "区域不支持：" + targetProvince + "。当前可查询：" + properties.getRegionWhitelist()
                    + "。请告知用户数据范围限制，不要编造。";
        }
        if (StrUtil.isNotBlank(properties.getData().getLoadForecastUrl())) {
            // 生产环境可在此处调用真实负荷预测接口；当前实现按样例数据兜底并在结果中说明
            return buildFromSample(targetProvince, date, "负荷预测接口暂未接入，返回样例数据");
        }
        return buildFromSample(targetProvince, date, null);
    }

    private String buildFromSample(String province, String date, String note) {
        List<String[]> rows = PowerDataLoader.readCsv(SAMPLE_RESOURCE);
        TreeMap<Integer, double[]> curve = new TreeMap<>();
        String matchedDate = null;
        for (String[] row : rows) {
            // province,date,hour,loadMw,windMw,solarMw
            if (row.length < 6 || !row[0].trim().equals(province)
                    || (StrUtil.isNotBlank(date) && !row[1].trim().equals(date.trim()))) {
                continue;
            }
            matchedDate = row[1].trim();
            curve.put(Integer.parseInt(row[2].trim()), new double[]{
                    PowerDataLoader.parseDouble(row[3], 0),
                    PowerDataLoader.parseDouble(row[4], 0),
                    PowerDataLoader.parseDouble(row[5], 0)
            });
        }
        if (curve.isEmpty()) {
            return "未找到 " + province + " " + date + " 的负荷预测数据，请告知用户数据缺失，不要编造。";
        }
        List<Double> loadCurve = new ArrayList<>();
        List<Double> windCurve = new ArrayList<>();
        List<Double> solarCurve = new ArrayList<>();
        double maxLoad = Double.MIN_VALUE;
        double minLoad = Double.MAX_VALUE;
        int maxHour = 0;
        int minHour = 0;
        for (var entry : curve.entrySet()) {
            double load = entry.getValue()[0];
            loadCurve.add(PowerDataLoader.round(load));
            windCurve.add(PowerDataLoader.round(entry.getValue()[1]));
            solarCurve.add(PowerDataLoader.round(entry.getValue()[2]));
            if (load > maxLoad) {
                maxLoad = load;
                maxHour = entry.getKey();
            }
            if (load < minLoad) {
                minLoad = load;
                minHour = entry.getKey();
            }
        }
        JSONObject result = new JSONObject();
        result.set("province", province);
        result.set("date", matchedDate);
        result.set("unit", "MW");
        result.set("dataSource", "sample");
        result.set("maxLoad", PowerDataLoader.round(maxLoad));
        result.set("maxLoadHour", maxHour);
        result.set("minLoad", PowerDataLoader.round(minLoad));
        result.set("minLoadHour", minHour);
        result.set("peakValleyDiff", PowerDataLoader.round(maxLoad - minLoad));
        result.set("loadCurve", loadCurve);
        result.set("windCurve", windCurve);
        result.set("solarCurve", solarCurve);
        result.set("dataDisclaimer", "样例数据仅用于功能演示，不可作为交易依据；请以电网调度机构发布数据为准。");
        if (StrUtil.isNotBlank(note)) {
            result.set("note", note);
        }
        return JSONUtil.toJsonPrettyStr(result);
    }
}
