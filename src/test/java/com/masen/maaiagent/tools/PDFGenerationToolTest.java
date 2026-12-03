package com.masen.maaiagent.tools;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

class PDFGenerationToolTest {

    @Test
    void generatePDF() {
        PDFGenerationTool tool = new PDFGenerationTool();
        String fileName = "江苏2025年6月交易决策报告.pdf";
        String content = "江苏 2025 年 6 月电力交易决策报告：中长期合约 10000 MWh，均价 420 元/MWh；"
                + "预测用电量 10200 MWh；建议申报比例 中长期 75% + 现货 25%。";
        String result = tool.generatePDF(fileName, content);
        Assertions.assertTrue(result.contains("PDF 生成成功"), result);
        Assertions.assertTrue(result.endsWith(".pdf"), result);
    }
}
