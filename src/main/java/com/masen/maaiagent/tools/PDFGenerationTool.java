package com.masen.maaiagent.tools;

import cn.hutool.core.io.FileUtil;
import cn.hutool.core.util.StrUtil;
import com.itextpdf.kernel.font.PdfFont;
import com.itextpdf.kernel.font.PdfFontFactory;
import com.itextpdf.kernel.pdf.PdfDocument;
import com.itextpdf.kernel.pdf.PdfWriter;
import com.itextpdf.layout.Document;
import com.itextpdf.layout.element.Paragraph;
import com.masen.maaiagent.constant.FileConstant;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

/**
 * PDF 生成工具（用于导出电力交易决策报告、咨询报告等）。
 */
@Slf4j
public class PDFGenerationTool {

    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ofPattern("yyyyMMdd");

    @Tool(name = "generatePDF",
            description = "生成 PDF 文件并保存到服务器，用于导出电力交易决策报告、业务咨询报告等。返回文件保存路径。",
            returnDirect = false)
    public String generatePDF(
            @ToolParam(description = "PDF 文件名，例如 江苏2025年6月交易决策报告.pdf") String fileName,
            @ToolParam(description = "PDF 正文内容（纯文本）") String content) {
        String fileDir = FileConstant.REPORT_DIR;
        String safeFileName = StrUtil.blankToDefault(fileName, "电力交易决策报告.pdf");
        if (!safeFileName.toLowerCase().endsWith(".pdf")) {
            safeFileName = safeFileName + ".pdf";
        }
        // 避免同名覆盖：追加日期前缀
        String filePath = fileDir + "/" + LocalDate.now().format(DATE_FORMATTER) + "_" + safeFileName;
        try {
            FileUtil.mkdir(fileDir);
            try (PdfWriter writer = new PdfWriter(filePath);
                 PdfDocument pdf = new PdfDocument(writer);
                 Document document = new Document(pdf)) {
                document.setFont(resolveChineseFont());
                document.add(new Paragraph(content));
            }
            return "PDF 生成成功，保存路径：" + filePath;
        } catch (Exception e) {
            log.error("PDF 生成失败", e);
            return "PDF 生成失败：" + e.getMessage();
        }
    }

    /**
     * 优先使用中文内置字体；若运行环境缺少 font-asian 则退回默认字体，
     * 保证功能可用（中文可能显示为方框，需要运维补齐字体依赖）。
     */
    private PdfFont resolveChineseFont() {
        try {
            return PdfFontFactory.createFont("STSongStd-Light", "UniGB-UCS2-H");
        } catch (Exception e) {
            log.warn("中文 PDF 字体不可用，退回默认字体：{}", e.getMessage());
            try {
                return PdfFontFactory.createFont();
            } catch (Exception ignored) {
                return null;
            }
        }
    }
}
