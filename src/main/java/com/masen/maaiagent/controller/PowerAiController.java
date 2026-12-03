package com.masen.maaiagent.controller;

import com.masen.maaiagent.agent.PowerTradeAgent;
import com.masen.maaiagent.app.PowerKbApp;
import com.masen.maaiagent.config.PowerTradeProperties;
import com.masen.maaiagent.rag.PowerKbIngestionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.MediaType;
import org.springframework.http.codec.ServerSentEvent;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import reactor.core.publisher.Flux;

import java.io.IOException;

/**
 * 电力行业 AI 接口。
 */
@RestController
@RequestMapping("/ai")
@Tag(name = "电力 AI 平台", description = "电力行业知识库问答与电力交易决策 Agent")
public class PowerAiController {

    @Resource
    private PowerKbApp powerKbApp;

    @Resource
    private PowerKbIngestionService powerKbIngestionService;

    /**
     * Agent 内部持有会话状态，通过 prototype 作用域为每次请求创建新实例
     */
    @Resource
    private ObjectProvider<PowerTradeAgent> powerTradeAgentProvider;

    @Resource
    private PowerTradeProperties powerTradeProperties;

    // ==================== 功能一：电力行业知识库 RAG ====================

    /**
     * 同步调用电力知识库应用。
     */
    @GetMapping("/power/kb/chat/sync")
    @Operation(summary = "电力知识库问答（同步）", description = "支持多轮对话记忆，可选按知识分类过滤")
    public String doChatWithPowerKbSync(
            @Parameter(description = "用户问题") @RequestParam String message,
            @Parameter(description = "会话 ID") @RequestParam String chatId,
            @Parameter(description = "知识分类：电价政策/市场规则/绿电绿证/需求响应/并网接入，可为空")
            @RequestParam(required = false) String category) {
        return powerKbApp.doChatWithKb(message, chatId, category);
    }

    /**
     * SSE 流式调用电力知识库应用。
     */
    @GetMapping(value = "/power/kb/chat/sse", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    @Operation(summary = "电力知识库问答（SSE 流式）")
    public Flux<String> doChatWithPowerKbSSE(
            @RequestParam String message,
            @RequestParam String chatId,
            @RequestParam(required = false) String category) {
        return powerKbApp.doChatWithKbByStream(message, chatId, category);
    }

    /**
     * SSE 流式调用（ServerSentEvent 包装）。
     */
    @GetMapping("/power/kb/chat/server_sent_event")
    @Operation(summary = "电力知识库问答（ServerSentEvent）")
    public Flux<ServerSentEvent<String>> doChatWithPowerKbServerSentEvent(
            @RequestParam String message,
            @RequestParam String chatId,
            @RequestParam(required = false) String category) {
        return powerKbApp.doChatWithKbByStream(message, chatId, category)
                .map(chunk -> ServerSentEvent.<String>builder()
                        .data(chunk)
                        .build());
    }

    /**
     * SSE 流式调用（SseEmitter 包装）。
     */
    @GetMapping("/power/kb/chat/sse_emitter")
    @Operation(summary = "电力知识库问答（SseEmitter）")
    public SseEmitter doChatWithPowerKbSseEmitter(
            @RequestParam String message,
            @RequestParam String chatId,
            @RequestParam(required = false) String category) {
        // 创建一个超时时间较长的 SseEmitter
        SseEmitter sseEmitter = new SseEmitter(180000L);
        powerKbApp.doChatWithKbByStream(message, chatId, category)
                .subscribe(chunk -> {
                    try {
                        sseEmitter.send(chunk);
                    } catch (IOException e) {
                        sseEmitter.completeWithError(e);
                    }
                }, sseEmitter::completeWithError, sseEmitter::complete);
        return sseEmitter;
    }

    /**
     * 生成电力业务咨询报告（结构化输出）。
     */
    @GetMapping("/power/kb/report")
    @Operation(summary = "电力业务咨询报告（结构化输出）")
    public PowerKbApp.PowerKbReport doChatWithPowerKbReport(
            @RequestParam String message,
            @RequestParam String chatId) {
        return powerKbApp.doChatWithReport(message, chatId);
    }

    /**
     * 重建电力知识库（知识库更新后调用）。
     */
    @PostMapping("/admin/reindex")
    @Operation(summary = "重建电力知识库", description = "重新加载 document 目录下的 Markdown 并写入向量库")
    public PowerKbIngestionService.IngestResult reindex(
            @Parameter(description = "是否先清空历史向量") @RequestParam(defaultValue = "true") boolean clearFirst) {
        // 未配置 Key 时快速失败，避免触发长时间的无效远程调用与重试
        if (!powerKbIngestionService.isApiKeyConfigured()) {
            throw new IllegalStateException(
                    "未配置有效的 DASHSCOPE_API_KEY，无法构建知识库。请配置环境变量 DASHSCOPE_API_KEY 后重试。");
        }
        return powerKbIngestionService.ingest(clearFirst);
    }

    /**
     * 查看知识库构建状态。
     */
    @GetMapping("/admin/reindex/status")
    @Operation(summary = "查看知识库构建状态")
    public PowerKbIngestionService.IngestResult reindexStatus() {
        return powerKbIngestionService.getLastResult();
    }

    // ==================== 功能二：电力交易决策 Agent ====================

    /**
     * 电力交易决策 Agent（SSE 流式输出每一步的思考与工具调用结果）。
     */
    @GetMapping("/power/trade/agent/chat")
    @Operation(summary = "电力交易决策 Agent（SSE 流式）",
            description = "基于 ReAct 自主规划：取数 → 校验 → 测算 → 结论，流式返回每一步执行结果")
    public SseEmitter doChatWithPowerTradeAgent(
            @Parameter(description = "决策问题，例如：江苏 2025-06-01 帮我做次日前申报决策")
            @RequestParam String message,
            @Parameter(description = "省份，可选，用于区域白名单校验")
            @RequestParam(required = false) String province) {
        checkRegion(province);
        return powerTradeAgentProvider.getObject().runStream(message);
    }

    /**
     * 电力交易决策（同步执行，返回各步骤结果文本）。
     */
    @PostMapping("/power/trade/decision")
    @Operation(summary = "电力交易决策（同步）", description = "阻塞执行，返回完整步骤结果，便于脚本化调用与留档")
    public String doPowerTradeDecision(
            @Parameter(description = "决策问题") @RequestParam String message,
            @Parameter(description = "省份，可选") @RequestParam(required = false) String province) {
        checkRegion(province);
        return powerTradeAgentProvider.getObject().run(message);
    }

    /**
     * 区域白名单校验，避免把不支持的省份数据喂给模型。
     */
    private void checkRegion(String province) {
        if (province != null && !province.isBlank() && !powerTradeProperties.isRegionSupported(province)) {
            throw new IllegalArgumentException("暂不支持的区域：" + province
                    + "，当前支持：" + powerTradeProperties.getRegionWhitelist());
        }
    }
}
