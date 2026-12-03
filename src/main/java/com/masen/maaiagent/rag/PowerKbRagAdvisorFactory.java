package com.masen.maaiagent.rag;

import com.masen.maaiagent.config.PowerKbRagProperties;
import org.springframework.ai.chat.client.advisor.api.Advisor;
import org.springframework.ai.rag.advisor.RetrievalAugmentationAdvisor;
import org.springframework.ai.rag.retrieval.search.DocumentRetriever;
import org.springframework.ai.rag.retrieval.search.VectorStoreDocumentRetriever;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.filter.Filter;
import org.springframework.ai.vectorstore.filter.FilterExpressionBuilder;

/**
 * 基于「文档检索器 + 上下文增强器」的 RAG Advisor 工厂。
 * <p>
 * 与 {@code QuestionAnswerAdvisor} 的区别：支持按知识分类（category）精确过滤，
 * 用于「只查电价政策」「只查现货市场规则」这类定向问答。
 */
public final class PowerKbRagAdvisorFactory {

    private PowerKbRagAdvisorFactory() {
    }

    /**
     * 创建带分类过滤的 RAG Advisor。
     *
     * @param vectorStore  向量存储
     * @param category     知识分类（可为空，为空表示全库检索）
     * @param ragProperties 检索参数（topK / 相似度阈值）
     * @return RAG 检索增强顾问
     */
    public static Advisor createPowerKbRagAdvisor(VectorStore vectorStore,
                                                  String category,
                                                  PowerKbRagProperties ragProperties) {
        VectorStoreDocumentRetriever.Builder retrieverBuilder = VectorStoreDocumentRetriever.builder()
                .vectorStore(vectorStore)
                .similarityThreshold(ragProperties.getSimilarityThreshold())
                .topK(ragProperties.getTopK());
        if (category != null && !category.isBlank()) {
            Filter.Expression expression = new FilterExpressionBuilder()
                    .eq(PowerKbMetadata.CATEGORY, category)
                    .build();
            retrieverBuilder.filterExpression(expression);
        }
        DocumentRetriever documentRetriever = retrieverBuilder.build();
        return RetrievalAugmentationAdvisor.builder()
                .documentRetriever(documentRetriever)
                .queryAugmenter(PowerKbQueryAugmenterFactory.createInstance())
                .build();
    }
}
