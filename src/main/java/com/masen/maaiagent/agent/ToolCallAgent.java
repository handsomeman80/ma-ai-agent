package com.masen.maaiagent.agent;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import com.masen.maaiagent.agent.model.AgentState;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.tool.ToolCallingChatOptions;
import org.springframework.ai.model.tool.ToolCallingManager;
import org.springframework.ai.model.tool.ToolExecutionResult;
import org.springframework.ai.tool.ToolCallback;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/**
 * 处理工具调用的基础代理类，具体实现了 think 和 act 方法，可以用作创建实例的父类
 */
@EqualsAndHashCode(callSuper = true)
@Data
@Slf4j
public class ToolCallAgent extends ReActAgent {

    // 可用的工具
    private final ToolCallback[] availableTools;

    // 保存工具调用信息的响应结果（要调用那些工具）
    private ChatResponse toolCallChatResponse;

    // 工具调用管理者
    private final ToolCallingManager toolCallingManager;

    // 禁用 Spring AI 内置的工具调用机制，自己维护选项和消息上下文
    private final ChatOptions chatOptions;

    // 模型不再调用工具时给出的最终答复（作为决策结论回传给前端）
    private String finalAnswer;

    public ToolCallAgent(ToolCallback[] availableTools) {
        super();
        this.availableTools = availableTools;
        this.toolCallingManager = ToolCallingManager.builder().build();
        // 禁用 Spring AI 内置的工具调用机制，自己维护选项和消息上下文。
        // 使用与模型无关的 ToolCallingChatOptions，便于在通义千问 / DeepSeek 之间切换（ReAct 流程不变）。
        this.chatOptions = ToolCallingChatOptions.builder()
                .internalToolExecutionEnabled(false)
                .build();
    }

    /**
     * 处理当前状态并决定下一步行动
     *
     * @return 是否需要执行行动
     */
    @Override
    public boolean think() {
        // 1、校验提示词，拼接用户提示词
        if (StrUtil.isNotBlank(getNextStepPrompt())) {
            UserMessage userMessage = new UserMessage(getNextStepPrompt());
            getMessageList().add(userMessage);
        }
        // 2、调用 AI 大模型，获取工具调用结果
        List<Message> messageList = getMessageList();
        Prompt prompt = new Prompt(messageList, this.chatOptions);
        try {
            ChatResponse chatResponse = getChatClient().prompt(prompt)
                    .system(getSystemPrompt())
                    // 注意：必须用 toolCallbacks，不能用 tools()
                    // Spring AI 1.0.0 的 tools(Object...) 会把入参当作"带 @Tool 方法的对象"重新解析，
                    // 传入已经是 ToolCallback 的数组会抛
                    // "No @Tool annotated methods found in MethodToolCallback... use .toolCallbacks() instead of .tool()"
                    .toolCallbacks(availableTools)
                    .call()
                    .chatResponse();
            // 记录响应，用于等下 Act
            this.toolCallChatResponse = chatResponse;
            // 3、解析工具调用结果，获取要调用的工具
            // 助手消息
            AssistantMessage assistantMessage = chatResponse.getResult().getOutput();
            // 获取要调用的工具列表
            List<AssistantMessage.ToolCall> toolCallList = assistantMessage.getToolCalls();
            // 输出提示信息
            String result = assistantMessage.getText();
            log.info(getName() + "的思考：" + result);
            log.info(getName() + "选择了 " + toolCallList.size() + " 个工具来使用");
            String toolCallInfo = toolCallList.stream()
                    .map(toolCall -> String.format("工具名称：%s，参数：%s", toolCall.name(), toolCall.arguments()))
                    .collect(Collectors.joining("\n"));
            log.info(toolCallInfo);
            // 如果不需要调用工具，返回 false
            if (toolCallList.isEmpty()) {
                // 只有不调用工具时，才需要手动记录助手消息
                getMessageList().add(assistantMessage);
                // 这通常是模型给出的最终结论（例如交易决策建议），需要回传给前端展示
                this.finalAnswer = StrUtil.isBlank(result) ? null : result;
                // 模型已给出结论，结束执行，避免继续空转直到 maxSteps
                setState(AgentState.FINISHED);
                return false;
            } else {
                // 需要调用工具时，无需记录助手消息，因为调用工具时会自动记录
                return true;
            }
        } catch (Exception e) {
            log.error(getName() + "的思考过程遇到了问题：" + e.getMessage(), e);
            getMessageList().add(new AssistantMessage("处理时遇到了错误：" + e.getMessage()));
            // 抛出到 ReActAgent.step()，让上层把"步骤执行失败"返回给用户，
            // 而不是伪装成"思考完成 - 无需行动"继续空转 12 步
            throw new IllegalStateException("思考阶段失败：" + e.getMessage(), e);
        }
    }

    /**
     * 模型未发起工具调用时，把它的最终答复（决策结论）作为本步结果返回，
     * 否则前端只能看到"无需行动"，看不到真正的建议。
     */
    @Override
    protected String noActionResult() {
        return StrUtil.isBlank(finalAnswer) ? AgentConstants.NO_ACTION : finalAnswer;
    }

    /**
     * 执行工具调用并处理结果
     *
     * @return 执行结果
     */
    @Override
    public String act() {
        if (!toolCallChatResponse.hasToolCalls()) {
            return "没有工具需要调用";
        }
        // 调用工具
        Prompt prompt = new Prompt(getMessageList(), this.chatOptions);
        ToolExecutionResult toolExecutionResult = toolCallingManager.executeToolCalls(prompt, toolCallChatResponse);
        // 记录消息上下文，conversationHistory 已经包含了助手消息和工具调用返回的结果
        setMessageList(toolExecutionResult.conversationHistory());
        ToolResponseMessage toolResponseMessage = (ToolResponseMessage) CollUtil.getLast(toolExecutionResult.conversationHistory());
        // 判断是否调用了终止工具
        boolean terminateToolCalled = toolResponseMessage.getResponses().stream()
                .anyMatch(response -> response.name().equals("doTerminate"));
        String results = toolResponseMessage.getResponses().stream()
                // 展示用：把 JSON 转成可读条目（模型上下文中仍是完整原始结果）
                .map(response -> ToolResultFormatter.format(response.name(), response.responseData()))
                .collect(Collectors.joining("\n\n"));
        log.info(results);
        if (terminateToolCalled) {
            // 任务结束：模型往往直接调用 terminate，不输出结论，
            // 这里补一次总结调用，把决策结论回传给前端
            String summary = StrUtil.isBlank(this.finalAnswer) ? summarize() : this.finalAnswer;
            setState(AgentState.FINISHED);
            if (StrUtil.isNotBlank(summary)) {
                return results + "\n\n**【决策结论】**\n\n" + summary;
            }
        }
        return results;
    }

    /**
     * 让模型基于已获取的数据与测算结果输出最终结论（不再调用工具）。
     */
    private String summarize() {
        try {
            List<Message> messages = new ArrayList<>(getMessageList());
            messages.add(new UserMessage("""
                    请基于以上已经获取的数据与测算结果，输出最终决策结论（不要再调用任何工具）：
                    1) 申报电量比例建议（中长期 / 现货）与理由；
                    2) 电费与度电均价的关键数字；
                    3) 主要风险点与止损条件；
                    4) 结尾给出免责声明：以上为基于当前数据的情景推演，不构成交易建议，最终以电力交易中心披露为准。
                    要求：结论先行、条理清晰、控制在 300 字以内。
                    """));
            ChatResponse response = getChatClient()
                    .prompt(new Prompt(messages, this.chatOptions))
                    .system(getSystemPrompt())
                    .call()
                    .chatResponse();
            String text = response.getResult().getOutput().getText();
            this.finalAnswer = StrUtil.isBlank(text) ? null : text;
            return this.finalAnswer;
        } catch (Exception e) {
            log.warn("生成最终决策结论失败：{}", e.getMessage());
            return null;
        }
    }
}
