package com.masen.maaiagent.agent;

import jakarta.annotation.Resource;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.test.context.SpringBootTest;

/**
 * 电力交易决策 Agent 测试。
 * <p>
 * 注意：会真实调用大模型并执行工具，需要配置环境变量 DASHSCOPE_API_KEY 才会执行（未配置时自动跳过）。
 */
@SpringBootTest
@EnabledIfEnvironmentVariable(named = "DASHSCOPE_API_KEY", matches = ".+")
class PowerTradeAgentTest {

    @Resource
    private ObjectProvider<PowerTradeAgent> powerTradeAgentProvider;

    @Test
    void run() {
        PowerTradeAgent powerTradeAgent = powerTradeAgentProvider.getObject();
        String userPrompt = "我是江苏一家售电公司的交易员，管理 10000 MWh 的月度合约（均价 420 元/MWh），"
                + "预测 6 月用电量 10200 MWh。请查询 2025-06-01 的日前现货电价和负荷预测，"
                + "测算本月电费与偏差考核，并给出申报策略建议。";
        String answer = powerTradeAgent.run(userPrompt);
        Assertions.assertNotNull(answer);
        Assertions.assertFalse(answer.isBlank());
    }

    @Test
    void everyRequestGetsFreshAgent() {
        PowerTradeAgent first = powerTradeAgentProvider.getObject();
        PowerTradeAgent second = powerTradeAgentProvider.getObject();
        Assertions.assertNotSame(first, second, "Agent 持有会话状态，每次请求应获得新实例");
    }
}
