package com.masen.maaiagent.tools;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest
@EnabledIfEnvironmentVariable(named = "SEARCH_API_KEY", matches = ".+")
class WebSearchToolTest {

    @Value("${search-api.api-key:}")
    private String searchApiKey;

    @Test
    void searchWeb() {
        WebSearchTool webSearchTool = new WebSearchTool(searchApiKey);
        String query = "江苏 2025 年电力现货市场 交易规则";
        String result = webSearchTool.searchWeb(query);
        Assertions.assertNotNull(result);
        // 未配置 Key 时应给出明确提示，而不是抛异常
        if (searchApiKey == null || searchApiKey.isBlank()) {
            Assertions.assertTrue(result.contains("未配置"), result);
        }
    }
}
