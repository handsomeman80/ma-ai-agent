package com.masen.maaiagent.rag;

import com.masen.maaiagent.config.PowerKbRagProperties;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.filter.FilterExpressionBuilder;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 电力知识库构建服务。
 * <p>
 * 设计要点：
 * <ul>
 *     <li>知识库在应用启动完成后异步构建，构建失败不会导致应用启动失败（RAG 会返回兜底话术）；</li>
 *     <li>支持通过管理接口重新构建，便于知识库更新后热加载；</li>
 *     <li>{@code app.rag.reindex=true} 或手动重建时会先清理旧向量，避免重复灌库。</li>
 * </ul>
 */
@Component
@Slf4j
public class PowerKbIngestionService {

    /**
     * 构建知识库使用独立线程，避免阻塞应用启动与请求线程
     */
    private static final Executor INGEST_EXECUTOR = Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(runnable, "power-kb-ingest");
        thread.setDaemon(true);
        return thread;
    });

    private final PowerKbDocumentLoader documentLoader;

    private final MyTokenTextSplitter tokenTextSplitter;

    private final PowerKbKeywordEnricher keywordEnricher;

    private final VectorStore powerKbVectorStore;

    private final PowerKbRagProperties ragProperties;

    private final AtomicBoolean ingesting = new AtomicBoolean(false);

    private final List<String> ingestedDocumentIds = new ArrayList<>();

    @Value("${spring.ai.dashscope.api-key:}")
    private String dashScopeApiKey;

    private volatile IngestResult lastResult;

    public PowerKbIngestionService(PowerKbDocumentLoader documentLoader,
                                   MyTokenTextSplitter tokenTextSplitter,
                                   PowerKbKeywordEnricher keywordEnricher,
                                   @Qualifier("powerKbVectorStore") VectorStore powerKbVectorStore,
                                   PowerKbRagProperties ragProperties) {
        this.documentLoader = documentLoader;
        this.tokenTextSplitter = tokenTextSplitter;
        this.keywordEnricher = keywordEnricher;
        this.powerKbVectorStore = powerKbVectorStore;
        this.ragProperties = ragProperties;
    }

    /**
     * 应用启动后异步构建知识库：失败只记录日志，不影响应用可用性，也不阻塞主线程。
     */
    @EventListener(ApplicationReadyEvent.class)
    public void ingestOnStartup() {
        if (!ragProperties.isIngestOnStartup()) {
            log.info("跳过启动时知识库构建（app.rag.ingest-on-startup=false），可调用 POST /ai/admin/reindex 手动构建");
            return;
        }
        if (!hasValidApiKey()) {
            log.warn("未配置有效的 DASHSCOPE_API_KEY，跳过启动时知识库构建（避免无效调用）。"
                    + "配置 Key 后可调用 POST /ai/admin/reindex 构建知识库。");
            return;
        }
        CompletableFuture.runAsync(() -> {
            try {
                IngestResult result = ingest(ragProperties.isReindex());
                log.info("知识库构建完成：{}", result);
            } catch (Exception e) {
                log.error("知识库构建失败，RAG 将返回兜底话术。请检查 Embedding 模型 API Key 与网络，" +
                        "修复后可调用 POST /ai/admin/reindex 重试。原因：{}", e.getMessage(), e);
            }
        }, INGEST_EXECUTOR);
    }

    /**
     * 校验 API Key 是否已配置（占位值视为未配置，避免无意义的远程调用与重试）。
     */
    private boolean hasValidApiKey() {
        return dashScopeApiKey != null && !dashScopeApiKey.isBlank()
                && !"your-api-key".equalsIgnoreCase(dashScopeApiKey.trim());
    }

    /**
     * 对外暴露：当前是否配置了可用的 Embedding API Key，供管理接口快速失败。
     */
    public boolean isApiKeyConfigured() {
        return hasValidApiKey();
    }

    /**
     * 构建（或重建）知识库。
     *
     * @param clearFirst 是否先清理旧向量
     * @return 构建结果
     */
    public IngestResult ingest(boolean clearFirst) {
        if (!ingesting.compareAndSet(false, true)) {
            throw new IllegalStateException("知识库正在构建中，请稍后再试");
        }
        long start = System.currentTimeMillis();
        try {
            List<Document> documents = documentLoader.loadMarkdowns();
            if (documents.isEmpty()) {
                throw new IllegalStateException("知识库为空，请检查 src/main/resources/document 下的 Markdown 文件");
            }
            List<Document> segments = tokenTextSplitter.splitCustomized(documents);
            if (ragProperties.isKeywordEnrichEnabled()) {
                segments = keywordEnricher.enrichDocuments(segments);
            }
            if (clearFirst) {
                clearVectorStore();
            }
            // 分批写入：DashScope Embedding 单次最多 25 条文本，一次性提交全部分片会整批失败
            int batchSize = Math.max(1, ragProperties.getEmbeddingBatchSize());
            int total = segments.size();
            int written = 0;
            for (int from = 0; from < total; from += batchSize) {
                List<Document> batch = segments.subList(from, Math.min(from + batchSize, total));
                powerKbVectorStore.add(batch);
                written += batch.size();
                log.info("知识库向量化进度：{}/{}", written, total);
            }
            ingestedDocumentIds.clear();
            segments.forEach(document -> ingestedDocumentIds.add(document.getId()));
            long elapsed = System.currentTimeMillis() - start;
            IngestResult result = new IngestResult(segments.size(), ragProperties.getVectorStore(),
                    LocalDateTime.now(), elapsed);
            this.lastResult = result;
            return result;
        } finally {
            ingesting.set(false);
        }
    }

    /**
     * 最近一次构建结果，未构建时返回 null。
     */
    public IngestResult getLastResult() {
        return lastResult;
    }

    private void clearVectorStore() {
        try {
            powerKbVectorStore.delete(new FilterExpressionBuilder().ne(PowerKbMetadata.CATEGORY, "__none__").build());
            log.info("已清理历史向量数据");
        } catch (Exception e) {
            log.warn("按元数据清理向量库失败，改为按文档 ID 清理：{}", e.getMessage());
            if (!ingestedDocumentIds.isEmpty()) {
                powerKbVectorStore.delete(new ArrayList<>(ingestedDocumentIds));
                ingestedDocumentIds.clear();
            }
        }
    }

    /**
     * 知识库构建结果。
     *
     * @param segments    知识片段数量
     * @param vectorStore 向量库类型
     * @param buildTime   构建时间
     * @param elapsedMillis 耗时（毫秒）
     */
    public record IngestResult(int segments, String vectorStore, LocalDateTime buildTime, long elapsedMillis) {
    }
}
