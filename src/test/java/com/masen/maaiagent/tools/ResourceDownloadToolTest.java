package com.masen.maaiagent.tools;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

public class ResourceDownloadToolTest {

    @Test
    public void testDownloadResource() {
        ResourceDownloadTool tool = new ResourceDownloadTool();
        // 国家能源局官网图标，用于验证下载链路
        String url = "https://www.nea.gov.cn/favicon.ico";
        String fileName = "nea-favicon.ico";
        String result = tool.downloadResource(url, fileName);
        Assertions.assertNotNull(result);
    }

    @Test
    public void invalidUrlIsRejected() {
        ResourceDownloadTool tool = new ResourceDownloadTool();
        String result = tool.downloadResource("file:///etc/passwd", "bad.txt");
        Assertions.assertTrue(result.contains("不合法"), result);
    }
}
