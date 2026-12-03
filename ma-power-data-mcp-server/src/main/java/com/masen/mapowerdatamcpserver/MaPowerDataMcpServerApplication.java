package com.masen.mapowerdatamcpserver;

import com.masen.mapowerdatamcpserver.tools.PowerMarketDataTool;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.ai.tool.method.MethodToolCallbackProvider;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;

/**
 * 电力市场数据 MCP 服务启动类。
 * <p>
 * 通过 Spring AI MCP Server 暴露电力市场数据工具（现货电价、负荷预测、绿证与消纳权重），
 * 供主应用（MCP Client）或任意 MCP 客户端调用。
 */
@SpringBootApplication
public class MaPowerDataMcpServerApplication {

    public static void main(String[] args) {
        SpringApplication.run(MaPowerDataMcpServerApplication.class, args);
    }

    @Bean
    public ToolCallbackProvider powerMarketDataTools(PowerMarketDataTool powerMarketDataTool) {
        return MethodToolCallbackProvider.builder()
                .toolObjects(powerMarketDataTool)
                .build();
    }

}
