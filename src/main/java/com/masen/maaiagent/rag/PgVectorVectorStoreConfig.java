package com.masen.maaiagent.rag;

import com.masen.maaiagent.config.PowerKbRagProperties;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.pgvector.PgVectorStore;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.springframework.ai.vectorstore.pgvector.PgVectorStore.PgDistanceType.COSINE_DISTANCE;
import static org.springframework.ai.vectorstore.pgvector.PgVectorStore.PgIndexType.HNSW;

/**
 * PgVector 向量库配置（生产环境推荐）。
 * <p>
 * 启用方式：{@code app.rag.vector-store=pgvector}，并配置 {@code spring.datasource.*}。
 * 需要数据库已安装 {@code vector} 扩展：
 * <pre>
 * CREATE DATABASE ma_ai_agent;
 * \c ma_ai_agent
 * CREATE EXTENSION IF NOT EXISTS vector;
 * </pre>
 */
@Configuration
@Slf4j
@ConditionalOnProperty(prefix = "app.rag", name = "vector-store", havingValue = "pgvector")
public class PgVectorVectorStoreConfig {

    @Bean(name = "powerKbVectorStore")
    public VectorStore powerKbVectorStore(JdbcTemplate jdbcTemplate,
                                          EmbeddingModel dashscopeEmbeddingModel,
                                          PowerKbRagProperties ragProperties) {
        log.info("电力知识库使用 PgVector 向量库：schema={}，table={}，dimensions={}，embeddingBatchSize={}",
                ragProperties.getSchemaName(), ragProperties.getVectorTableName(),
                ragProperties.getDimensions(), ragProperties.getEmbeddingBatchSize());
        return PgVectorStore.builder(jdbcTemplate, dashscopeEmbeddingModel)
                .dimensions(ragProperties.getDimensions())
                .distanceType(COSINE_DISTANCE)
                .indexType(HNSW)
                .initializeSchema(ragProperties.isInitializeSchema())
                .schemaName(ragProperties.getSchemaName())
                .vectorTableName(ragProperties.getVectorTableName())
                // DashScope Embedding 单次最多 25 条，必须分批，否则整批失败
                .maxDocumentBatchSize(ragProperties.getEmbeddingBatchSize())
                .build();
    }
}
