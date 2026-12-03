package com.masen.maaiagent.agent;

import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 工具结果展示格式化器。
 * <p>
 * 工具的原始返回值是给模型看的 JSON，直接透传到前端会出现大量 {@code \n}、{@code \"}
 * 与 24 点曲线数组，非常难读。这里把 JSON 转成便于阅读的 Markdown 条目：
 * <ul>
 *     <li>标量字段 → 中文条目（带单位）</li>
 *     <li>长数组（曲线）→ 只给"点数 + 均值 + 峰谷"，不铺开</li>
 *     <li>非 JSON 文本 → 原样返回，并修掉字面量转义符</li>
 * </ul>
 * 注意：这里只影响"回显给用户"的文本，模型上下文中的工具结果仍是完整原始数据。
 */
@Slf4j
public final class ToolResultFormatter {

    /**
     * 标题行最大字符数
     */
    private static final int MAX_LINE_CHARS = 400;

    /**
     * 字段中文名映射
     */
    private static final Map<String, String> LABELS = new LinkedHashMap<>();

    /**
     * 需要按"曲线摘要"展示的数组字段
     */
    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    static {
        LABELS.put("province", "省份");
        LABELS.put("date", "日期");
        LABELS.put("month", "月份");
        LABELS.put("marketType", "市场类型");
        LABELS.put("dataSource", "数据来源");
        LABELS.put("unit", "单位");
        LABELS.put("avgPrice", "平均电价");
        LABELS.put("maxPrice", "最高电价");
        LABELS.put("minPrice", "最低电价");
        LABELS.put("peakValleySpread", "峰谷价差");
        LABELS.put("maxLoad", "最大负荷");
        LABELS.put("maxLoadHour", "最大负荷时刻");
        LABELS.put("minLoad", "最小负荷");
        LABELS.put("minLoadHour", "最小负荷时刻");
        LABELS.put("peakValleyDiff", "峰谷差");
        LABELS.put("greenPowerPrice", "绿电成交均价");
        LABELS.put("greenCertPriceLow", "绿证价格下限");
        LABELS.put("greenCertPriceHigh", "绿证价格上限");
        LABELS.put("quotaCompletionRate", "消纳责任权重完成度");
        LABELS.put("gapToQuota", "距考核目标");
        LABELS.put("priceUnit", "计价单位");
        LABELS.put("dataDisclaimer", "数据说明");
        LABELS.put("note", "备注");
        LABELS.put("error", "错误信息");
        LABELS.put("curve", "电价曲线");
        LABELS.put("loadCurve", "负荷曲线");
        LABELS.put("windCurve", "风电出力曲线");
        LABELS.put("solarCurve", "光伏出力曲线");
        LABELS.put("prices", "价格序列");
    }

    private ToolResultFormatter() {
    }

    /**
     * 格式化单个工具结果。
     *
     * @param toolName 工具名
     * @param raw      工具原始返回
     * @return Markdown 文本
     */
    public static String format(String toolName, String raw) {
        String cleaned = unwrapJsonString(raw);
        if (cleaned == null || cleaned.isBlank()) {
            return "**" + toolName + " 返回**：无内容";
        }
        String trimmed = cleaned.trim();
        if (trimmed.startsWith("{") && trimmed.endsWith("}")) {
            try {
                return "**" + toolName + " 查询结果**\n" + formatObject(JSONUtil.parseObj(trimmed));
            } catch (Exception e) {
                log.debug("工具结果不是合法 JSON，按文本展示：{}", e.getMessage());
            }
        }
        return "**" + toolName + " 返回**\n\n" + shrink(cleaned);
    }

    /**
     * Spring AI 的执行链会把字符串结果再 JSON 序列化一次，
     * 得到形如 {@code "{\n \"province\": \"江苏\" }"} 的"带引号字符串"。
     * 这里先按 JSON 字符串字面量还原，再判断内部是不是 JSON 对象。
     */
    private static String unwrapJsonString(String raw) {
        if (raw == null) {
            return null;
        }
        String text = raw.trim();
        if (text.length() >= 2 && text.startsWith("\"") && text.endsWith("\"")) {
            try {
                return OBJECT_MAPPER.readValue(text, String.class);
            } catch (Exception e) {
                log.debug("工具结果字符串还原失败，按原文处理：{}", e.getMessage());
            }
        }
        return unescape(raw);
    }

    private static String formatObject(JSONObject json) {
        List<String> lines = new ArrayList<>();
        List<String> notes = new ArrayList<>();
        for (String key : json.keySet()) {
            Object value = json.get(key);
            String label = LABELS.getOrDefault(key, key);
            if ("dataDisclaimer".equals(key) || "note".equals(key)) {
                if (value != null && !String.valueOf(value).isBlank()) {
                    notes.add(String.valueOf(value));
                }
                continue;
            }
            if (value instanceof JSONArray array) {
                lines.add("- " + label + "：" + summarizeArray(array));
                continue;
            }
            if (value instanceof JSONObject object) {
                lines.add("- " + label + "：" + object.toString());
                continue;
            }
            if (value == null || String.valueOf(value).isBlank()) {
                continue;
            }
            lines.add("- " + label + "：" + value + unitSuffix(label, value));
        }
        StringBuilder builder = new StringBuilder();
        if (lines.isEmpty()) {
            builder.append("- 无有效字段\n");
        } else {
            builder.append(String.join("\n", lines)).append("\n");
        }
        if (!notes.isEmpty()) {
            builder.append("\n> ").append(String.join("；", notes)).append("\n");
        }
        return builder.toString();
    }

    /**
     * 数组只给统计信息，避免把 24/96 点曲线铺满界面。
     */
    private static String summarizeArray(JSONArray array) {
        if (array.isEmpty()) {
            return "空";
        }
        if (array.size() <= 6) {
            return array.toString();
        }
        List<Double> numbers = new ArrayList<>();
        for (Object item : array) {
            if (item instanceof Number number) {
                numbers.add(number.doubleValue());
            }
        }
        if (numbers.size() != array.size()) {
            return "共 " + array.size() + " 项";
        }
        double avg = numbers.stream().mapToDouble(Double::doubleValue).average().orElse(0);
        double max = numbers.stream().mapToDouble(Double::doubleValue).max().orElse(0);
        double min = numbers.stream().mapToDouble(Double::doubleValue).min().orElse(0);
        return String.format("%d 个点（均值 %.2f，最高 %.2f，最低 %.2f）", numbers.size(), avg, max, min);
    }

    private static String unitSuffix(String label, Object value) {
        if (!(value instanceof Number)) {
            return "";
        }
        // 时刻类字段是"第几个小时"，不能加单位
        if (label.contains("时刻") || label.contains("时段")) {
            return "";
        }
        if (label.contains("电价") || label.contains("价差") || label.contains("均价")) {
            return " 元/MWh";
        }
        if (label.contains("负荷") || label.contains("峰谷差")) {
            return " MW";
        }
        if (label.contains("完成度") || label.contains("目标")) {
            return " %";
        }
        return "";
    }

    /**
     * 修掉字面量转义符（部分链路会把换行/引号转义后透传）。
     */
    private static String unescape(String text) {
        if (text == null) {
            return null;
        }
        if (!text.contains("\\n") && !text.contains("\\\"")) {
            return text;
        }
        return text.replace("\\r\\n", "\n")
                .replace("\\n", "\n")
                .replace("\\t", "\t")
                .replace("\\\"", "\"");
    }

    /**
     * 纯文本结果做长度保护，避免一条消息刷屏。
     */
    private static String shrink(String text) {
        String normalized = text.replaceAll("\n{3,}", "\n\n").trim();
        if (normalized.length() <= MAX_LINE_CHARS) {
            return normalized;
        }
        return normalized.substring(0, MAX_LINE_CHARS) + "\n\n> 内容较长，已截断展示";
    }
}
