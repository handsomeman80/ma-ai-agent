package com.masen.maaiagent.tools;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

class WebScrapingToolTest {

    @Test
    void scrapeWebPage() {
        WebScrapingTool webScrapingTool = new WebScrapingTool();
        // 国家能源局官网，用于验证抓取链路
        String url = "https://www.nea.gov.cn";
        String result = webScrapingTool.scrapeWebPage(url);
        Assertions.assertNotNull(result);
    }

    @Test
    void invalidUrlIsRejected() {
        WebScrapingTool webScrapingTool = new WebScrapingTool();
        String result = webScrapingTool.scrapeWebPage("file:///c:/windows/win.ini");
        Assertions.assertTrue(result.contains("不合法"), result);
    }
}
