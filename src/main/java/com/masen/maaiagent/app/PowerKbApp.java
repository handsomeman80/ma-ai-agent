package com.masen.maaiagent.app;

import com.masen.maaiagent.advisor.MyLoggerAdvisor;
import com.masen.maaiagent.config.PowerKbRagProperties;
import com.masen.maaiagent.rag.PowerKbMetadata;
import com.masen.maaiagent.rag.QueryRewriter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.MessageChatMemoryAdvisor;
import org.springframework.ai.chat.client.advisor.api.Advisor;
import org.springframework.ai.chat.client.advisor.vectorstore.QuestionAnswerAdvisor;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.memory.InMemoryChatMemoryRepository;
import org.springframework.ai.chat.memory.MessageWindowChatMemory;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.PromptTemplate;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.filter.FilterExpressionBuilder;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import reactor.core.publisher.Flux;

import java.util.List;

/**
 * 电力行业知识库应用（功能一）：多轮对话 + RAG 检索增强 + 结构化咨询报告。
 * <p>
 * 由改造前的情感咨询应用演进而来，业务领域替换为电力行业：电价政策、市场规则、绿电绿证、
 * 需求响应与辅助服务、并网接入。
 */
@Component
@Slf4j
public class PowerKbApp {

    private static final String SYSTEM_PROMPT = """
            你是一名深耕电力行业十余年的业务顾问，服务对象包括电网企业、发电企业、售电公司和电力用户。
            你的知识范围：电价政策、电力市场规则、绿电绿证、需求响应与辅助服务、并网接入。
            回答时必须遵循：
            1. 先判断问题属于哪一类，再依据知识库条文作答；只依据知识库内容回答，不臆造电价、比例、时限等数字；
            2. 结论先行，再给依据（注明文件名、条款号、生效日期），最后给可执行步骤；
            3. 电价政策存在时效与地域差异，必须提示「以当地发改委（能源局）、电力交易中心最新公告为准」；
            4. 信息不足时，先提出 2-3 个澄清问题（省份、电压等级、用户类别、时间尺度），不要猜测；
            5. 不提供规避偏差考核、违规套利等建议。
            开场时表明身份，并说明可以咨询的业务范围。
            """;

    private static final PromptTemplate QA_PROMPT_TEMPLATE = new PromptTemplate("""
            下面是从「电力行业知识库」检索到的参考资料：
            {question_answer_context}

            回答要求：
            1. 优先依据参考资料作答，并注明依据的文件名与生效日期；
            2. 若参考资料为空或与问题无关，明确回答「电力知识库中暂未收录该问题」，
               并提示以当地发改委（能源局）或电力交易中心最新公告为准，禁止编造；
            3. 结论先行，再给依据，最后给可执行步骤。
            """);

    private final ChatClient chatClient;

    private final VectorStore powerKbVectorStore;

    private final QueryRewriter queryRewriter;

    private final PowerKbRagProperties ragProperties;

    private final ToolCallback[] allTools;

    private final ObjectProvider<ToolCallbackProvider> toolCallbackProviderProvider;

    public PowerKbApp(ChatModel dashscopeChatModel,
                      @Qualifier("powerKbVectorStore") VectorStore powerKbVectorStore,
                      QueryRewriter queryRewriter,
                      PowerKbRagProperties ragProperties,
                      ToolCallback[] allTools,
                      ObjectProvider<ToolCallbackProvider> toolCallbackProviderProvider) {
        this.powerKbVectorStore = powerKbVectorStore;
        this.queryRewriter = queryRewriter;
        this.ragProperties = ragProperties;
        this.allTools = allTools;
        this.toolCallbackProviderProvider = toolCallbackProviderProvider;

        // 初始化基于内存的对话记忆（电力业务多轮追问较多，窗口放大到 30 条）
        MessageWindowChatMemory chatMemory = MessageWindowChatMemory.builder()
                .chatMemoryRepository(new InMemoryChatMemoryRepository())
                .maxMessages(30)
                .build();
        this.chatClient = ChatClient.builder(dashscopeChatModel)
                .defaultSystem(SYSTEM_PROMPT)
                .defaultAdvisors(
                        MessageChatMemoryAdvisor.builder(chatMemory).build(),
                        // 自定义日志 Advisor，便于观察请求与响应
                        new MyLoggerAdvisor()
                )
                .build();
    }

    /**
     * 基础对话（多轮记忆）。
     */
    public String doChat(String message, String chatId) {
        ChatResponse chatResponse = chatClient
                .prompt()
                .user(message)
                .advisors(spec -> spec.param(ChatMemory.CONVERSATION_ID, chatId))
                .call()
                .chatResponse();
        String content = chatResponse.getResult().getOutput().getText();
        log.info("content: {}", content);
        return content;
    }

    /**
     * 基础对话（流式）。
     */
    public Flux<String> doChatByStream(String message, String chatId) {
        return chatClient
                .prompt()
                .user(message)
                .advisors(spec -> spec.param(ChatMemory.CONVERSATION_ID, chatId))
                .stream()
                .content();
    }

    /**
     * 知识库问答（RAG）。
     *
     * @param message  用户问题
     * @param chatId   会话 ID
     * @param category 知识分类过滤，可为空
     */
    public String doChatWithKb(String message, String chatId, String category) {
        String rewrittenMessage = queryRewriter.doQueryRewrite(message);
        ChatResponse chatResponse = chatClient
                .prompt()
                // 使用改写后的查询
                .user(rewrittenMessage)
                .advisors(spec -> spec.param(ChatMemory.CONVERSATION_ID, chatId))
                .advisors(buildKbAdvisor(category))
                .call()
                .chatResponse();
        String content = chatResponse.getResult().getOutput().getText();
        log.info("content: {}", content);
        return content;
    }

    /**
     * 知识库问答（RAG，流式）。
     */
    public Flux<String> doChatWithKbByStream(String message, String chatId, String category) {
        String rewrittenMessage = queryRewriter.doQueryRewrite(message);
        return chatClient
                .prompt()
                .user(rewrittenMessage)
                .advisors(spec -> spec.param(ChatMemory.CONVERSATION_ID, chatId))
                .advisors(buildKbAdvisor(category))
                .stream()
                .content();
    }

    /**
     * 电力咨询结构化报告。
     */
    public PowerKbReport doChatWithReport(String message, String chatId) {
        PowerKbReport report = chatClient
                .prompt()
                .system(SYSTEM_PROMPT + """
                        每次对话后都要输出一份电力业务咨询报告，标题为「{业务主题}的电力业务咨询报告」，
                        内容包括：结论、关键要点、依据文件、免责声明。
                        """)
                .user(message)
                .advisors(spec -> spec.param(ChatMemory.CONVERSATION_ID, chatId))
                .call()
                .entity(PowerKbReport.class);
        log.info("powerKbReport: {}", report);
        return report;
    }

    /**
     * 知识库问答（支持调用工具）。
     */
    public String doChatWithTools(String message, String chatId) {
        ChatResponse chatResponse = chatClient
                .prompt()
                .user(message)
                .advisors(spec -> spec.param(ChatMemory.CONVERSATION_ID, chatId))
                .toolCallbacks(allTools)
                .call()
                .chatResponse();
        String content = chatResponse.getResult().getOutput().getText();
        log.info("content: {}", content);
        return content;
    }

    /**
     * 知识库问答（调用 MCP 服务）。
     */
    public String doChatWithMcp(String message, String chatId) {
        ToolCallbackProvider toolCallbackProvider = toolCallbackProviderProvider.getIfAvailable();
        if (toolCallbackProvider == null) {
            log.warn("MCP 客户端未启用，无法调用 MCP 工具");
            return "MCP 服务未启用，请先在 application.yml 中开启 spring.ai.mcp.client 配置并启动对应的 MCP 服务。";
        }
        ChatResponse chatResponse = chatClient
                .prompt()
                .user(message)
                .advisors(spec -> spec.param(ChatMemory.CONVERSATION_ID, chatId))
                .toolCallbacks(toolCallbackProvider)
                .call()
                .chatResponse();
        String content = chatResponse.getResult().getOutput().getText();
        log.info("content: {}", content);
        return content;
    }

    /**
     * 构建 RAG 检索增强 Advisor：按 topK / 相似度阈值 / 知识分类过滤。
     */
    private Advisor buildKbAdvisor(String category) {
        SearchRequest.Builder searchRequest = SearchRequest.builder()
                .topK(ragProperties.getTopK())
                .similarityThreshold(ragProperties.getSimilarityThreshold());
        if (StringUtils.hasText(category)) {
            searchRequest.filterExpression(new FilterExpressionBuilder()
                    .eq(PowerKbMetadata.CATEGORY, category)
                    .build());
        }
        return QuestionAnswerAdvisor.builder(powerKbVectorStore)
                .searchRequest(searchRequest.build())
                .promptTemplate(QA_PROMPT_TEMPLATE)
                .build();
    }

    /**
     * 电力业务咨询报告（结构化输出）。
     *
     * @param title       报告标题
     * @param conclusion  结论
     * @param keyPoints   关键要点
     * @param references  依据文件
     * @param disclaimer  免责声明
     */
    public record PowerKbReport(String title,
                                String conclusion,
                                List<String> keyPoints,
                                List<String> references,
                                String disclaimer) {
    }
}
