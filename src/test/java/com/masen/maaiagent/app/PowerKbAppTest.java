package com.masen.maaiagent.app;

import jakarta.annotation.Resource;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.UUID;

/**
 * 电力知识库应用测试。
 * <p>
 * 注意：以下用例会真实调用大模型，需要配置环境变量 DASHSCOPE_API_KEY 才会执行（未配置时自动跳过）。
 */
@SpringBootTest
@EnabledIfEnvironmentVariable(named = "DASHSCOPE_API_KEY", matches = ".+")
class PowerKbAppTest {

    @Resource
    private PowerKbApp powerKbApp;

    @Test
    void testChat() {
        String chatId = UUID.randomUUID().toString();
        // 第一轮：自我介绍
        String message = "你好，我是江苏一家售电公司的交易员";
        String answer = powerKbApp.doChat(message, chatId);
        Assertions.assertNotNull(answer);
        Assertions.assertFalse(answer.isBlank());
        // 第二轮：业务咨询
        message = "我想了解代理购电和直接参与市场交易的区别";
        answer = powerKbApp.doChat(message, chatId);
        Assertions.assertNotNull(answer);
        // 第三轮：多轮记忆验证
        message = "我刚才说我是哪个省的？做什么工作的？刚跟你说过，帮我回忆一下";
        answer = powerKbApp.doChat(message, chatId);
        Assertions.assertNotNull(answer);
        Assertions.assertTrue(answer.contains("江苏"), "多轮对话记忆应能回忆起省份");
    }

    @Test
    void doChatWithReport() {
        String chatId = UUID.randomUUID().toString();
        String message = "我们是一家江苏的工商业用户，月用电量 200 万度，想了解怎么降低电费成本";
        PowerKbApp.PowerKbReport report = powerKbApp.doChatWithReport(message, chatId);
        Assertions.assertNotNull(report);
        Assertions.assertNotNull(report.title());
        Assertions.assertFalse(report.keyPoints().isEmpty(), "结构化报告应包含关键要点");
    }

    @Test
    void doChatWithRag() {
        String chatId = UUID.randomUUID().toString();
        String message = "工商业用户的峰谷时段是怎么划分的？";
        String answer = powerKbApp.doChatWithKb(message, chatId, null);
        Assertions.assertNotNull(answer);
        Assertions.assertFalse(answer.isBlank());
    }

    @Test
    void doChatWithKbCategoryFilter() {
        String chatId = UUID.randomUUID().toString();
        String message = "绿证和 CCER 有什么区别？";
        String answer = powerKbApp.doChatWithKb(message, chatId, "绿电绿证");
        Assertions.assertNotNull(answer);
        Assertions.assertFalse(answer.isBlank());
    }

    @Test
    void doChatWithTools() {
        // 联网搜索：电力政策/市场新闻
        testMessage("最近有哪些关于电力现货市场建设的政策？");
        // 文件操作：保存交易台账
        testMessage("把今天江苏的日前现货均价保存为文件");
        // PDF 生成：交易决策报告
        testMessage("生成一份《江苏 6 月电力交易决策报告》PDF，包含申报策略和风险提示");
    }

    private void testMessage(String message) {
        String chatId = UUID.randomUUID().toString();
        String answer = powerKbApp.doChatWithTools(message, chatId);
        Assertions.assertNotNull(answer);
    }

    @Test
    void doChatWithMcp() {
        String chatId = UUID.randomUUID().toString();
        String message = "帮我查询江苏明天的日前现货电价";
        String answer = powerKbApp.doChatWithMcp(message, chatId);
        Assertions.assertNotNull(answer);
    }
}
