package com.masen.maaiagent.tools;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;

/**
 * 网页抓取工具（用于抓取交易中心公告、政策原文页面）。
 */
public class WebScrapingTool {

    /**
     * 返回内容的最大字符数，避免撑爆模型上下文
     */
    private static final int MAX_CONTENT_LENGTH = 8000;

    @Tool(name = "scrapeWebPage",
            description = "抓取指定网页的文本内容（已去除脚本样式并截断到 8000 字），"
                    + "用于读取电力交易中心公告、政策原文等页面。")
    public String scrapeWebPage(
            @ToolParam(description = "要抓取的网页地址，必须以 http:// 或 https:// 开头") String url) {
        if (url == null || !(url.startsWith("http://") || url.startsWith("https://"))) {
            return "网址不合法：仅支持 http/https 协议的公开网页。";
        }
        try {
            Document document = Jsoup.connect(url)
                    .timeout(10000)
                    .userAgent("Mozilla/5.0 (compatible; MaAiAgent/1.0)")
                    .get();
            String text = document.body() == null ? document.text() : document.body().text();
            if (text.length() > MAX_CONTENT_LENGTH) {
                return text.substring(0, MAX_CONTENT_LENGTH) + "\n……（内容过长已截断）";
            }
            return text;
        } catch (Exception e) {
            return "网页抓取失败：" + e.getMessage() + "。请更换链接或提示用户手工核对。";
        }
    }
}
