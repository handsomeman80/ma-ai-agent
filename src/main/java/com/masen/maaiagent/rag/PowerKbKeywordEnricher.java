package com.masen.maaiagent.rag;

import jakarta.annotation.Resource;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.document.Document;
import org.springframework.ai.model.transformer.KeywordMetadataEnricher;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 基于 AI 的文档元信息增强器（为每个知识片段补充关键词）。
 * <p>
 * 注意：该增强器会逐块调用大模型，构建知识库较慢且产生费用，
 * 因此由 {@code app.rag.keyword-enrich-enabled} 控制，默认关闭。
 */
@Component
public class PowerKbKeywordEnricher {

    /**
     * 每个知识片段补充的关键词数量
     */
    private static final int KEYWORD_COUNT = 5;

    @Resource(name = "dashscopeChatModel")
    private ChatModel dashscopeChatModel;

    public List<Document> enrichDocuments(List<Document> documents) {
        KeywordMetadataEnricher keywordMetadataEnricher =
                new KeywordMetadataEnricher(dashscopeChatModel, KEYWORD_COUNT);
        return keywordMetadataEnricher.apply(documents);
    }
}
