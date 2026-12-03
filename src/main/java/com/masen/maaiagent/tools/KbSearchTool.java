package com.masen.maaiagent.tools;

import com.masen.maaiagent.config.PowerKbRagProperties;
import com.masen.maaiagent.rag.PowerKbMetadata;
import org.springframework.ai.document.Document;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.filter.FilterExpressionBuilder;
import org.springframework.util.StringUtils;

import java.util.List;

/**
 * 电力知识库检索工具：把「功能一（知识库 RAG）」以工具形式开放给交易决策 Agent，
 * 使决策结论可以引用政策条文原文。
 */
public class KbSearchTool {

    private final VectorStore powerKbVectorStore;

    private final PowerKbRagProperties ragProperties;

    public KbSearchTool(VectorStore powerKbVectorStore, PowerKbRagProperties ragProperties) {
        this.powerKbVectorStore = powerKbVectorStore;
        this.ragProperties = ragProperties;
    }

    @Tool(name = "searchPowerKb",
            description = "检索电力行业知识库（电价政策、市场规则、绿电绿证、需求响应、并网接入），"
                    + "返回政策原文片段与出处。做交易决策前应先用它核对规则依据，避免臆造规则。")
    public String searchPowerKb(
            @ToolParam(description = "检索问题，例如：江苏工商业峰谷电价时段划分") String query,
            @ToolParam(description = "知识分类过滤，可选：电价政策/市场规则/绿电绿证/需求响应/并网接入；为空表示全库检索",
                    required = false) String category) {
        SearchRequest.Builder requestBuilder = SearchRequest.builder()
                .query(query)
                .topK(Math.max(ragProperties.getTopK(), 4))
                // 工具检索放宽阈值，避免因阈值过高查不到依据
                .similarityThreshold(Math.min(ragProperties.getSimilarityThreshold(), 0.35));
        if (StringUtils.hasText(category)) {
            requestBuilder.filterExpression(new FilterExpressionBuilder()
                    .eq(PowerKbMetadata.CATEGORY, category.trim())
                    .build());
        }
        List<Document> documents;
        try {
            documents = powerKbVectorStore.similaritySearch(requestBuilder.build());
        } catch (Exception e) {
            return "知识库检索失败：" + e.getMessage() + "。请告知用户知识库暂不可用，不要编造政策依据。";
        }
        if (documents.isEmpty()) {
            return "知识库中未检索到与「" + query + "」相关的条文。请提示用户以当地发改委（能源局）"
                    + "或电力交易中心最新公告为准，不要编造依据。";
        }
        StringBuilder builder = new StringBuilder("【知识库检索结果】共 ").append(documents.size()).append(" 条\n");
        int index = 1;
        for (Document document : documents) {
            builder.append(String.format("%d. [%s] %s%n", index++,
                    document.getMetadata().getOrDefault(PowerKbMetadata.CATEGORY, "未分类"),
                    abbreviate(document.getText(), 300)));
            Object source = document.getMetadata().get(PowerKbMetadata.SOURCE);
            Object effectiveDate = document.getMetadata().get(PowerKbMetadata.EFFECTIVE_DATE);
            if (source != null || effectiveDate != null) {
                builder.append(String.format("   出处：%s %s%n",
                        source == null ? "" : source,
                        effectiveDate == null ? "" : "（生效日期：" + effectiveDate + "）"));
            }
        }
        builder.append("请基于以上条文作答，并注明出处。");
        return builder.toString();
    }

    private String abbreviate(String text, int maxLength) {
        if (text == null) {
            return "";
        }
        String normalized = text.replaceAll("\\s+", " ").trim();
        return normalized.length() <= maxLength ? normalized : normalized.substring(0, maxLength) + "...";
    }
}
