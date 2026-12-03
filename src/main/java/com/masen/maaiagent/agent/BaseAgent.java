package com.masen.maaiagent.agent;

import cn.hutool.core.util.StrUtil;
import com.masen.maaiagent.agent.model.AgentState;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;

/**
 * 抽象基础代理类，用于管理代理状态和执行流程。
 * <p>
 * 提供状态转换、内存管理和基于步骤的执行循环的基础功能。
 * 子类必须实现step方法。
 */
@Data
@Slf4j
public abstract class BaseAgent {

    // 核心属性
    private String name;

    // 提示词
    private String systemPrompt;
    private String nextStepPrompt;

    // 代理状态
    private AgentState state = AgentState.IDLE;

    // 执行步骤控制
    private int currentStep = 0;
    private int maxSteps = 10;

    // LLM 大模型
    private ChatClient chatClient;

    // Memory 记忆（需要自主维护会话上下文）
    private List<Message> messageList = new ArrayList<>();

    /**
     * 运行代理
     *
     * @param userPrompt 用户提示词
     * @return 执行结果
     */
    public String run(String userPrompt) {
        // 1、基础校验
        if (this.state != AgentState.IDLE) {
            throw new RuntimeException("Cannot run agent from state: " + this.state);
        }
        if (StrUtil.isBlank(userPrompt)) {
            throw new RuntimeException("Cannot run agent with empty user prompt");
        }
        // 2、执行，更改状态
        this.state = AgentState.RUNNING;
        // 记录消息上下文
        messageList.add(new UserMessage(userPrompt));
        // 保存结果列表
        List<String> results = new ArrayList<>();
        // 连续"无行动"步数，用于提前结束无进展的执行
        int idleSteps = 0;
        try {
            // 执行循环
            for (int i = 0; i < maxSteps && state != AgentState.FINISHED; i++) {
                int stepNumber = i + 1;
                currentStep = stepNumber;
                log.info("Executing step {}/{}", stepNumber, maxSteps);
                // 单步执行
                String stepResult = step();
                String result = "Step " + stepNumber + ": " + stepResult;
                results.add(result);
                // 步骤失败（如工具未正确注册、模型调用异常）立即结束，避免空转耗尽步数
                if (stepResult.startsWith(AgentConstants.STEP_FAILED_PREFIX)) {
                    state = AgentState.ERROR;
                    results.add("执行终止：第 " + stepNumber + " 步失败，已提前结束。");
                    break;
                }
                // 连续多步没有任何行动，说明模型未按预期调用工具，提前结束而不是跑满 maxSteps
                idleSteps = stepResult.startsWith(AgentConstants.NO_ACTION) ? idleSteps + 1 : 0;
                if (idleSteps >= AgentConstants.MAX_IDLE_STEPS) {
                    state = AgentState.FINISHED;
                    results.add("执行结束：连续 " + idleSteps + " 步没有产生任何行动，已提前结束（避免空耗步数）。");
                    break;
                }
            }
            // 检查是否超出步骤限制（仅在确实跑满步数时提示）
            if (currentStep >= maxSteps && state != AgentState.ERROR && !results.isEmpty()
                    && !results.get(results.size() - 1).startsWith("执行结束")) {
                state = AgentState.FINISHED;
                results.add("Terminated: Reached max steps (" + maxSteps + ")");
            }
            return String.join("\n", results);
        } catch (Exception e) {
            state = AgentState.ERROR;
            log.error("error executing agent", e);
            return "执行错误" + e.getMessage();
        } finally {
            // 3、清理资源
            this.cleanup();
        }
    }

    /**
     * 运行代理（流式输出）
     *
     * @param userPrompt 用户提示词
     * @return 执行结果
     */
    public SseEmitter runStream(String userPrompt) {
        // 创建一个超时时间较长的 SseEmitter
        SseEmitter sseEmitter = new SseEmitter(300000L); // 5 分钟超时
        // 异步线程池的上下文类加载器是系统类加载器，看不到 fat jar 内的资源
        // （例如 src/main/resources/data/*.csv 与 document/*.md），必须显式传递，
        // 否则工具里的 ClassPathResource 会误判"文件不存在"
        ClassLoader appClassLoader = Thread.currentThread().getContextClassLoader();
        // 使用线程异步处理，避免阻塞主线程
        CompletableFuture.runAsync(() -> {
            Thread currentThread = Thread.currentThread();
            ClassLoader originalClassLoader = currentThread.getContextClassLoader();
            currentThread.setContextClassLoader(appClassLoader);
            // 1、基础校验
            try {
                if (this.state != AgentState.IDLE) {
                    sseEmitter.send("错误：无法从状态运行代理：" + this.state);
                    sseEmitter.complete();
                    return;
                }
                if (StrUtil.isBlank(userPrompt)) {
                    sseEmitter.send("错误：不能使用空提示词运行代理");
                    sseEmitter.complete();
                    return;
                }
            } catch (Exception e) {
                sseEmitter.completeWithError(e);
            }
            // 2、执行，更改状态
            this.state = AgentState.RUNNING;
            // 记录消息上下文
            messageList.add(new UserMessage(userPrompt));
            // 保存结果列表
            List<String> results = new ArrayList<>();
            // 连续"无行动"步数，用于提前结束无进展的执行
            int idleSteps = 0;
            try {
                // 执行循环
                for (int i = 0; i < maxSteps && state != AgentState.FINISHED; i++) {
                    int stepNumber = i + 1;
                    currentStep = stepNumber;
                    log.info("Executing step {}/{}", stepNumber, maxSteps);
                    // 单步执行
                    String stepResult = step();
                    String result = "Step " + stepNumber + ": " + stepResult;
                    results.add(result);
                    // 输出当前每一步的结果到 SSE
                    sseEmitter.send(result);
                    // 步骤失败立即结束，避免空转并把真实原因暴露给前端
                    if (stepResult.startsWith(AgentConstants.STEP_FAILED_PREFIX)) {
                        state = AgentState.ERROR;
                        sseEmitter.send("执行终止：第 " + stepNumber + " 步失败，已提前结束。");
                        break;
                    }
                    // 连续多步没有行动，说明模型未按预期调用工具，提前结束
                    idleSteps = stepResult.startsWith(AgentConstants.NO_ACTION) ? idleSteps + 1 : 0;
                    if (idleSteps >= AgentConstants.MAX_IDLE_STEPS) {
                        state = AgentState.FINISHED;
                        sseEmitter.send("执行结束：连续 " + idleSteps
                                + " 步没有产生任何行动，已提前结束（避免空耗步数）。");
                        break;
                    }
                }
                // 检查是否超出步骤限制（仅在确实跑满步数时提示）
                if (currentStep >= maxSteps && state != AgentState.ERROR) {
                    state = AgentState.FINISHED;
                    results.add("Terminated: Reached max steps (" + maxSteps + ")");
                    sseEmitter.send("执行结束：达到最大步骤（" + maxSteps + "）");
                }
                // 正常完成：先发送结束标记，前端可据此判断"正常结束"而不是连接异常
                sseEmitter.send("[DONE]");
                sseEmitter.complete();
            } catch (Exception e) {
                state = AgentState.ERROR;
                log.error("error executing agent", e);
                try {
                    sseEmitter.send("执行错误：" + e.getMessage());
                    sseEmitter.complete();
                } catch (IOException ex) {
                    sseEmitter.completeWithError(ex);
                }
            } finally {
                // 3、清理资源
                this.cleanup();
                // 还原线程上下文类加载器，避免污染线程池中的复用线程
                currentThread.setContextClassLoader(originalClassLoader);
            }
        });

        // 设置超时回调
        sseEmitter.onTimeout(() -> {
            this.state = AgentState.ERROR;
            this.cleanup();
            log.warn("SSE connection timeout");
        });
        // 设置完成回调
        sseEmitter.onCompletion(() -> {
            if (this.state == AgentState.RUNNING) {
                this.state = AgentState.FINISHED;
            }
            this.cleanup();
            log.info("SSE connection completed");
        });
        return sseEmitter;
    }

    /**
     * 定义单个步骤
     *
     * @return
     */
    public abstract String step();

    /**
     * 清理资源
     */
    protected void cleanup() {
        // 子类可以重写此方法来清理资源
    }
}
