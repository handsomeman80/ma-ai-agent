package com.masen.maaiagent.support;

import com.masen.maaiagent.config.PowerKbRagProperties;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

/**
 * 测试用 Embedding 配置：用确定性假模型替换真实 DashScope Embedding，
 * 使 PgVector 读写链路可以在没有 API Key 的情况下被完整验证。
 */
@TestConfiguration
public class TestEmbeddingConfig {

    @Bean
    @Primary
    public EmbeddingModel fakeEmbeddingModel(PowerKbRagProperties ragProperties) {
        return new FakeEmbeddingModel(ragProperties.getDimensions());
    }
}
