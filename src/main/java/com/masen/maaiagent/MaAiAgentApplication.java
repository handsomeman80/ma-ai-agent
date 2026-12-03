package com.masen.maaiagent;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * 电力行业 AI 平台启动类。
 * <p>
 * 功能一：电力行业知识库 RAG（{@code /ai/power/kb/*}）<br>
 * 功能二：电力交易决策 Agent（{@code /ai/power/trade/*}）<br>
 * 注意：PgVector 需要数据源自动配置，因此不再排除 {@code DataSourceAutoConfiguration}。
 * 若只想离线跑内存向量库，设置 {@code APP_PROFILE=memory}。
 */
@SpringBootApplication
public class MaAiAgentApplication {

    public static void main(String[] args) {
        SpringApplication.run(MaAiAgentApplication.class, args);
    }

}
