package com.masen.maaiagent.rag;

import com.masen.maaiagent.config.PowerKbRagProperties;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.advisor.api.Advisor;
import org.springframework.ai.rag.advisor.RetrievalAugmentationAdvisor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.alibaba.cloud.ai.dashscope.api.DashScopeApi;
import com.alibaba.cloud.ai.dashscope.rag.DashScopeDocumentRetriever;
import com.alibaba.cloud.ai.dashscope.rag.DashScopeDocumentRetrieverOptions;

/**
 * 基于阿里云百炼知识库服务的 RAG 增强顾问（可选能力，默认关闭）。
 * <p>
 * 开启方式：{@code app.rag.cloud.enabled=true}，并在百炼控制台创建同名知识库索引。
 */
@Configuration
@Slf4j
@ConditionalOnProperty(prefix = "app.rag.cloud", name = "enabled", havingValue = "true")
public class PowerKbCloudAdvisorConfig {

    @Value("${spring.ai.dashscope.api-key}")
    private String dashScopeApiKey;

    @Bean
    public Advisor powerKbCloudAdvisor(PowerKbRagProperties ragProperties) {
        DashScopeApi dashScopeApi = DashScopeApi.builder()
                .apiKey(dashScopeApiKey)
                .build();
        String indexName = ragProperties.getCloud().getIndexName();
        log.info("启用阿里云百炼知识库：{}", indexName);
        DashScopeDocumentRetriever documentRetriever = new DashScopeDocumentRetriever(dashScopeApi,
                DashScopeDocumentRetrieverOptions.builder()
                        .withIndexName(indexName)
                        .build());
        return RetrievalAugmentationAdvisor.builder()
                .documentRetriever(documentRetriever)
                .build();
    }
}
