package com.masen.maaiagent.tools;

import cn.hutool.core.io.FileUtil;
import com.masen.maaiagent.constant.FileConstant;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;

/**
 * 文件操作工具类（保存交易台账、导出分析中间结果等）。
 */
public class FileOperationTool {

    private final String fileDir = FileConstant.FILE_SAVE_DIR + "/file";

    @Tool(name = "readFile", description = "读取服务器上已保存的文本文件内容（例如交易台账、分析结果）。")
    public String readFile(
            @ToolParam(description = "文件名，例如 江苏6月交易台账.txt") String fileName) {
        String filePath = fileDir + "/" + fileName;
        try {
            return FileUtil.readUtf8String(filePath);
        } catch (Exception e) {
            return "文件读取失败：" + e.getMessage();
        }
    }

    @Tool(name = "writeFile", description = "把文本内容保存为服务器上的文件（例如交易台账、测算明细）。返回文件路径。")
    public String writeFile(
            @ToolParam(description = "文件名，例如 江苏6月交易台账.txt") String fileName,
            @ToolParam(description = "要写入的文本内容") String content) {
        String filePath = fileDir + "/" + fileName;
        try {
            FileUtil.mkdir(fileDir);
            FileUtil.writeUtf8String(content, filePath);
            return "文件保存成功：" + filePath;
        } catch (Exception e) {
            return "文件写入失败：" + e.getMessage();
        }
    }
}
