package com.masen.maaiagent.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * 电力行业知识库（RAG）配置。
 */
@Data
@Component
@ConfigurationProperties(prefix = "app.rag")
public class PowerKbRagProperties {

    /**
     * 向量库实现：memory（内存，仅调试用）| pgvector
     */
    private String vectorStore = "memory";

    /**
     * 检索返回的文档数量
     */
    private int topK = 6;

    /**
     * 相似度阈值，低于该分数的文档会被丢弃
     */
    private double similarityThreshold = 0.55;

    /**
     * 是否在启动时自动构建知识库（需要可用的 Embedding 模型 API Key）
     */
    private boolean ingestOnStartup = true;

    /**
     * 构建知识库前是否先清空已有向量（避免重复灌库）
     */
    private boolean reindex = false;

    /**
     * 是否使用大模型为文档补充关键词元信息（会逐块调用模型，较慢且产生费用）
     */
    private boolean keywordEnrichEnabled = false;

    /**
     * 是否启用查询重写
     */
    private boolean queryRewriteEnabled = true;

    /**
     * 向量维度，必须与 Embedding 模型一致（text-embedding-v1 为 1536）
     */
    private int dimensions = 1536;

    /**
     * PgVector 表名
     */
    private String vectorTableName = "vector_store";

    /**
     * PgVector schema
     */
    private String schemaName = "public";

    /**
     * PgVector 建表语句是否自动执行（仅首次需要开启）
     */
    private boolean initializeSchema = true;

    /**
     * 单次向量化请求携带的最大文档数。
     * <p>
     * 注意：DashScope Embedding 接口单次最多 25 条文本，超过会直接抛
     * {@code IllegalArgumentException: The input texts limit 25}，
     * 因此灌库时必须分批调用，不能一次性把全部分片交给向量库。
     */
    private int embeddingBatchSize = 10;

    private final Cloud cloud = new Cloud();

    /**
     * 阿里云百炼知识库（可选，默认关闭）
     */
    @Data
    public static class Cloud {

        private boolean enabled = false;

        private String indexName = "电力行业知识库";
    }
}
