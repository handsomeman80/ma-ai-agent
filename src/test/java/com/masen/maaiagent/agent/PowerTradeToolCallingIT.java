package com.masen.maaiagent.agent;

import jakarta.annotation.Resource;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.test.context.SpringBootTest;

/**
 * 交易决策 Agent 的工具调用回归测试（需要真实 DASHSCOPE_API_KEY）。
 * <p>
 * 用于防止「模型能回复但从不调用工具」这类回归：用例要求 Agent 至少成功调用一次工具。
 */
@SpringBootTest
@EnabledIfEnvironmentVariable(named = "DASHSCOPE_API_KEY", matches = ".+")
class PowerTradeToolCallingIT {

    @Resource
    private ObjectProvider<PowerTradeAgent> powerTradeAgentProvider;

    @Test
    void shouldCallTools() {
        PowerTradeAgent agent = powerTradeAgentProvider.getObject();
        String result = agent.run("请查询江苏 2025-06-01 的日前现货电价，并告诉我均价是多少。");

        System.out.println("=== AGENT RESULT START ===");
        System.out.println(result);
        System.out.println("=== AGENT RESULT END ===");

        Assertions.assertTrue(result.contains("工具 "),
                "Agent 应当调用工具，但结果中没有工具调用记录：" + result);
    }
}
