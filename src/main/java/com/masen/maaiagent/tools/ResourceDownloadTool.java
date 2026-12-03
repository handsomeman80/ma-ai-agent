package com.masen.maaiagent.tools;

import cn.hutool.core.io.FileUtil;
import cn.hutool.http.HttpUtil;
import com.masen.maaiagent.constant.FileConstant;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;

import java.io.File;

/**
 * 资源下载工具（下载政策原文、交易公告附件等）。
 */
public class ResourceDownloadTool {

    @Tool(name = "downloadResource",
            description = "从给定 URL 下载资源（政策原文、公告附件、报表等）并保存到服务器，返回保存路径。")
    public String downloadResource(
            @ToolParam(description = "资源地址，必须以 http:// 或 https:// 开头") String url,
            @ToolParam(description = "保存的文件名，例如 江苏现货市场规则.pdf") String fileName) {
        if (url == null || !(url.startsWith("http://") || url.startsWith("https://"))) {
            return "下载地址不合法：仅支持 http/https 协议。";
        }
        String fileDir = FileConstant.FILE_SAVE_DIR + "/download";
        String filePath = fileDir + "/" + fileName;
        try {
            FileUtil.mkdir(fileDir);
            HttpUtil.downloadFile(url, new File(filePath), 30000);
            return "资源下载成功，保存路径：" + filePath;
        } catch (Exception e) {
            return "资源下载失败：" + e.getMessage();
        }
    }
}
