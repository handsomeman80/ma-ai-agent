package com.masen.maaiagent.tools;

import com.masen.maaiagent.config.PowerKbRagProperties;
import com.masen.maaiagent.config.PowerTradeProperties;
import org.springframework.ai.support.ToolCallbacks;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 集中的工具注册类：通用工具 + 电力业务工具。
 */
@Configuration
public class ToolRegistration {

    @Value("${search-api.api-key:}")
    private String searchApiKey;

    @Value("${app.tools.terminal-enabled:false}")
    private boolean terminalEnabled;

    @Bean
    public ToolCallback[] allTools(@Qualifier("powerKbVectorStore") VectorStore powerKbVectorStore,
                                   PowerKbRagProperties ragProperties,
                                   PowerTradeProperties tradeProperties) {
        FileOperationTool fileOperationTool = new FileOperationTool();
        WebSearchTool webSearchTool = new WebSearchTool(searchApiKey);
        WebScrapingTool webScrapingTool = new WebScrapingTool();
        ResourceDownloadTool resourceDownloadTool = new ResourceDownloadTool();
        PDFGenerationTool pdfGenerationTool = new PDFGenerationTool();
        TerminateTool terminateTool = new TerminateTool();

        // 电力业务工具
        SpotPriceTool spotPriceTool = new SpotPriceTool(tradeProperties);
        LoadForecastTool loadForecastTool = new LoadForecastTool(tradeProperties);
        ContractPositionTool contractPositionTool = new ContractPositionTool();
        SettlementCalculatorTool settlementCalculatorTool = new SettlementCalculatorTool();
        GreenPowerTool greenPowerTool = new GreenPowerTool();
        KbSearchTool kbSearchTool = new KbSearchTool(powerKbVectorStore, ragProperties);

        if (terminalEnabled) {
            return ToolCallbacks.from(
                    fileOperationTool,
                    webSearchTool,
                    webScrapingTool,
                    resourceDownloadTool,
                    new TerminalOperationTool(),
                    pdfGenerationTool,
                    terminateTool,
                    spotPriceTool,
                    loadForecastTool,
                    contractPositionTool,
                    settlementCalculatorTool,
                    greenPowerTool,
                    kbSearchTool
            );
        }
        // 生产环境默认不注册终端命令工具（高危）
        return ToolCallbacks.from(
                fileOperationTool,
                webSearchTool,
                webScrapingTool,
                resourceDownloadTool,
                pdfGenerationTool,
                terminateTool,
                spotPriceTool,
                loadForecastTool,
                contractPositionTool,
                settlementCalculatorTool,
                greenPowerTool,
                kbSearchTool
        );
    }
}
