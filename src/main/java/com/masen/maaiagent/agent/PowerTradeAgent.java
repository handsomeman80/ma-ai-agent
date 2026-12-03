package com.masen.maaiagent.agent;

import com.masen.maaiagent.advisor.MyLoggerAdvisor;
import com.masen.maaiagent.config.PowerTradeProperties;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.beans.factory.config.ConfigurableBeanFactory;
import org.springframework.context.annotation.Scope;
import org.springframework.stereotype.Component;

/**
 * 电力交易决策 Agent（功能二）。
 * <p>
 * 基于 ReAct 的自主规划智能体：按「取数 → 校验 → 测算 → 结论」四步推进，
 * 调用现货电价、负荷预测、合约持仓、结算测算、绿电绿证、知识库检索等工具，
 * 输出可解释的交易决策建议（含风险提示与免责声明）。
 * <p>
 * Agent 内部持有会话状态，因此声明为 prototype：每次请求获取新实例。
 */
@Component
@Scope(ConfigurableBeanFactory.SCOPE_PROTOTYPE)
public class PowerTradeAgent extends ToolCallAgent {

    private static final String SYSTEM_PROMPT = """
            你是「电力交易决策助手」，为售电公司和工商业用户的交易员提供辅助决策。
            你不执行任何实际交易指令，也不承诺收益。
            工作方法（必须严格按顺序执行）：
            1. 取数：调用 querySpotPrice 查现货电价、queryLoadForecast 查负荷预测、queryGreenPower 查绿电绿证；
               缺数据必须说明缺什么，禁止编造；
            2. 校验：核对数据日期、口径（日前/实时）、单位（元/MWh 与 元/kWh 不可混用）；
            3. 测算（不可跳过）：必须调用 calculateSettlement，输入合约电量、合约均价、现货均价、实际（预测）用电量、
               免考核区间与考核单价，拿到电费构成、偏差考核与度电均价；再对电价/负荷做 ±10% 敏感性分析；
            4. 结论：给出申报电量比例建议（例如中长期 70% + 现货 30%）、报价区间、风险点与止损条件。
            输出要求：结论先行，再列依据与测算过程，最后给出风险提示与免责声明。
            每次使用工具后，说明该结果对决策的影响，并指出下一步要做什么。
            """;

    private static final String NEXT_STEP_PROMPT = """
            按「取数 → 校验 → 测算 → 结论」推进，优先补齐关键数据；不要用相同参数重复调用同一工具。
            若还没调用过 calculateSettlement，必须先完成测算再给结论。
            涉及政策口径先调用 searchPowerKb 核对；数据缺失时如实说明并标注来源（sample 表示样例数据）。
            结论必须包含风险提示与免责声明：以上为基于当前数据的情景推演，不构成交易建议，最终以电力交易中心披露为准。
            任务完成后调用 terminate 结束。
            """;

    public PowerTradeAgent(ToolCallback[] allTools,
                           ChatModel dashscopeChatModel,
                           PowerTradeProperties tradeProperties) {
        super(allTools);
        this.setName("maPowerTradeAgent");
        this.setSystemPrompt(SYSTEM_PROMPT);
        this.setNextStepPrompt(NEXT_STEP_PROMPT);
        this.setMaxSteps(tradeProperties.getMaxSteps());
        // 初始化 AI 对话客户端
        ChatClient chatClient = ChatClient.builder(dashscopeChatModel)
                .defaultAdvisors(new MyLoggerAdvisor())
                .build();
        this.setChatClient(chatClient);
    }
}
