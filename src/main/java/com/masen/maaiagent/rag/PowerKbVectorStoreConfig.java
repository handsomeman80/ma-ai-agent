package com.masen.maaiagent.rag;

import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.vectorstore.SimpleVectorStore;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 内存向量库配置（SimpleVectorStore）。
 * <p>
 * 仅用于本地调试与单元测试：进程重启后数据丢失，生产环境请使用 {@code app.rag.vector-store=pgvector}。
 */
@Configuration
@Slf4j
@ConditionalOnProperty(prefix = "app.rag", name = "vector-store", havingValue = "memory", matchIfMissing = true)
public class PowerKbVectorStoreConfig {

    /**
     * 电力知识库向量存储（与 PgVector 配置互斥，bean 名保持一致，便于上层无感切换）
     */
    @Bean(name = "powerKbVectorStore")
    public VectorStore powerKbVectorStore(EmbeddingModel dashscopeEmbeddingModel) {
        log.info("电力知识库使用内存向量库（SimpleVectorStore），仅建议本地调试使用");
        return SimpleVectorStore.builder(dashscopeEmbeddingModel).build();
    }
}
