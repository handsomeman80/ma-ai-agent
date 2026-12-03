package com.masen.maaiagent.tools;

import cn.hutool.http.HttpUtil;
import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 网页搜索工具（用于检索电力政策、市场新闻等公开信息）。
 */
public class WebSearchTool {

    private static final String SEARCH_API_URL = "https://www.searchapi.io/api/v1/search";

    /**
     * 最多返回的搜索结果条数
     */
    private static final int MAX_RESULTS = 5;

    private final String apiKey;

    public WebSearchTool(String apiKey) {
        this.apiKey = apiKey;
    }

    @Tool(name = "searchWeb",
            description = "使用百度搜索引擎检索电力行业政策、市场新闻与公开数据，返回前 5 条结果的标题、链接与摘要。")
    public String searchWeb(
            @ToolParam(description = "搜索关键词，例如：江苏 2025 年 电力现货市场 规则") String query) {
        if (apiKey == null || apiKey.isBlank()) {
            return "联网搜索未配置 API Key（search-api.api-key），无法检索。"
                    + "请改用知识库检索工具 searchPowerKb，或提示用户补充配置。";
        }
        Map<String, Object> paramMap = new HashMap<>();
        paramMap.put("q", query);
        paramMap.put("api_key", apiKey);
        paramMap.put("engine", "baidu");
        try {
            String response = HttpUtil.get(SEARCH_API_URL, paramMap, 10000);
            JSONObject jsonObject = JSONUtil.parseObj(response);
            JSONArray organicResults = jsonObject.getJSONArray("organic_results");
            if (organicResults == null || organicResults.isEmpty()) {
                return "未检索到与「" + query + "」相关的结果，请提示用户更换关键词或说明信息缺失。";
            }
            // 仅取前 N 条，且兼容结果不足 N 条的情况（修复原实现的越界问题）
            List<String> results = new ArrayList<>();
            for (int i = 0; i < Math.min(organicResults.size(), MAX_RESULTS); i++) {
                Object item = organicResults.get(i);
                if (item instanceof JSONObject result) {
                    results.add(String.format("- %s | %s | %s",
                            result.getStr("title", ""),
                            result.getStr("link", ""),
                            result.getStr("snippet", "")));
                }
            }
            return String.join("\n", results);
        } catch (Exception e) {
            return "联网搜索失败：" + e.getMessage() + "。请改用知识库检索工具，或告知用户联网检索暂不可用。";
        }
    }
}
