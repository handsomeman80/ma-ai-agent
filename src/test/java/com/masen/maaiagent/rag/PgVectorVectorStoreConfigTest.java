package com.masen.maaiagent.rag;

import com.masen.maaiagent.support.TestEmbeddingConfig;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;

import java.util.List;

/**
 * PgVector 向量库集成测试（真实连 PostgreSQL，验证建表、写入、相似度检索、重建去重）。
 * <p>
 * 运行前提：
 * <ul>
 *     <li>PostgreSQL 已启动，存在 {@code ma_ai_agent} 库并安装 {@code vector} 扩展；</li>
 *     <li>连接信息可用环境变量覆盖：PG_URL / PG_USERNAME / PG_PASSWORD。</li>
 * </ul>
 * Embedding 使用测试桩，不消耗大模型额度。
 */
@SpringBootTest
@Import(TestEmbeddingConfig.class)
@TestPropertySource(properties = {
        "app.rag.vector-store=pgvector",
        "app.rag.ingest-on-startup=false",
        "app.rag.keyword-enrich-enabled=false",
        "app.rag.query-rewrite-enabled=false",
        "app.rag.initialize-schema=true",
        "app.rag.dimensions=1536",
        // 排除真实 Embedding 自动配置，改由测试桩提供，避免多 Primary 冲突且不消耗大模型额度
        "spring.autoconfigure.exclude=com.alibaba.cloud.ai.autoconfigure.dashscope.DashScopeEmbeddingAutoConfiguration,"
                + "org.springframework.ai.model.ollama.autoconfigure.OllamaEmbeddingAutoConfiguration"
})
class PgVectorVectorStoreConfigTest {

    @Resource
    @Qualifier("powerKbVectorStore")
    private VectorStore powerKbVectorStore;

    @Resource
    private PowerKbIngestionService powerKbIngestionService;

    @Resource
    private JdbcTemplate jdbcTemplate;

    @Test
    void pgVectorVectorStore() {
        // 1. 真实构建一版知识库（文档来自 src/main/resources/document）
        PowerKbIngestionService.IngestResult first = powerKbIngestionService.ingest(true);
        Assertions.assertTrue(first.segments() >= 50,
                "知识库片段数应大于 50，实际为 " + first.segments());
        Assertions.assertEquals("pgvector", first.vectorStore());

        Integer countAfterFirst = jdbcTemplate.queryForObject("select count(*) from vector_store", Integer.class);
        Assertions.assertNotNull(countAfterFirst);
        Assertions.assertTrue(countAfterFirst >= 50, "PgVector 表中应有知识库向量，实际为 " + countAfterFirst);

        // 2. 相似度检索：应能命中电价政策相关片段
        List<Document> results = powerKbVectorStore.similaritySearch(SearchRequest.builder()
                .query("工商业用户峰谷电价时段是怎么划分的")
                .topK(3)
                .similarityThreshold(0.0)
                .build());
        Assertions.assertNotNull(results);
        Assertions.assertFalse(results.isEmpty(), "PgVector 相似度检索应返回结果");
        Assertions.assertTrue(results.stream()
                        .allMatch(document -> document.getMetadata().containsKey(PowerKbMetadata.CATEGORY)),
                "检索结果应保留 category 元信息");
        results.forEach(document -> System.out.printf("[PG检索] category=%s score=%s text=%.40s...%n",
                document.getMetadata().get(PowerKbMetadata.CATEGORY),
                document.getScore(),
                document.getText()));

        // 3. 重建去重：再次全量重建后，向量条数不应翻倍
        PowerKbIngestionService.IngestResult second = powerKbIngestionService.ingest(true);
        Integer countAfterSecond = jdbcTemplate.queryForObject("select count(*) from vector_store", Integer.class);
        Assertions.assertEquals(first.segments(), second.segments(), "两次构建的分片数应一致");
        Assertions.assertTrue(countAfterSecond <= countAfterFirst + 5,
                "重建应先清理旧向量，条数不应显著增长：" + countAfterFirst + " -> " + countAfterSecond);
    }
}
