package com.masen.maaiagent.rag;

import com.masen.maaiagent.config.PowerKbRagProperties;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.prompt.PromptTemplate;
import org.springframework.ai.rag.Query;
import org.springframework.ai.rag.preretrieval.query.transformation.QueryTransformer;
import org.springframework.ai.rag.preretrieval.query.transformation.RewriteQueryTransformer;
import org.springframework.stereotype.Component;

/**
 * 查询重写器：把口语化的用户问题改写成适合在电力行业知识库中检索的表述。
 */
@Component
@Slf4j
public class QueryRewriter {

    private static final PromptTemplate REWRITE_TEMPLATE = new PromptTemplate("""
            你是 {target} 的检索专家。请把用户问题改写为更适合在该知识库中检索的表述，要求：
            1. 补全省略的省份、电压等级、用户类别（居民/一般工商业/大工业）、时间尺度（年/月/日）和交易品种；
            2. 使用电力行业标准术语，例如「现货」→「电力现货市场」，「绿证」→「绿色电力证书」，
               「峰谷」→「峰谷分时电价」，「偏差」→「偏差电量考核」；
            3. 只输出改写后的问题，不要解释、不要回答、不要加引号。

            用户问题：{query}

            改写后的问题：""");

    private final QueryTransformer queryTransformer;

    private final PowerKbRagProperties ragProperties;

    public QueryRewriter(ChatModel dashscopeChatModel, PowerKbRagProperties ragProperties) {
        this.ragProperties = ragProperties;
        ChatClient.Builder builder = ChatClient.builder(dashscopeChatModel);
        this.queryTransformer = RewriteQueryTransformer.builder()
                .chatClientBuilder(builder)
                .targetSearchSystem("电力行业知识库")
                .promptTemplate(REWRITE_TEMPLATE)
                .build();
    }

    /**
     * 执行查询重写；未启用或调用失败时回退为原始问题，保证 RAG 主流程不中断。
     *
     * @param prompt 用户原始问题
     * @return 改写后的问题
     */
    public String doQueryRewrite(String prompt) {
        if (!ragProperties.isQueryRewriteEnabled()) {
            return prompt;
        }
        try {
            Query transformedQuery = queryTransformer.transform(new Query(prompt));
            String rewritten = transformedQuery.text();
            if (rewritten == null || rewritten.isBlank()) {
                log.warn("查询重写结果为空，回退为原始问题：{}", prompt);
                return prompt;
            }
            log.info("查询重写：{} -> {}", prompt, rewritten);
            return rewritten;
        } catch (Exception e) {
            log.warn("查询重写失败，回退为原始问题：{}，原因：{}", prompt, e.getMessage());
            return prompt;
        }
    }
}
