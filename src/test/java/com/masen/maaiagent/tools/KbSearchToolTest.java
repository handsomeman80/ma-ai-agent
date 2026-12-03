package com.masen.maaiagent.tools;

import com.masen.maaiagent.config.PowerKbRagProperties;
import com.masen.maaiagent.support.FakeEmbeddingModel;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SimpleVectorStore;
import org.springframework.ai.vectorstore.VectorStore;

import java.util.List;
import java.util.Map;

/**
 * 知识库检索工具测试（使用测试 Embedding 与内存向量库，离线可跑）。
 */
class KbSearchToolTest {

    private KbSearchTool tool;

    private PowerKbRagProperties properties;

    @BeforeEach
    void setUp() {
        properties = new PowerKbRagProperties();
        properties.setTopK(4);
        properties.setSimilarityThreshold(0.55);
        VectorStore vectorStore = SimpleVectorStore.builder(new FakeEmbeddingModel(512)).build();
        vectorStore.add(List.of(
                new Document("工商业用户的峰谷分时电价由省级价格主管部门划分时段，高峰、平段、低谷电价不同。",
                        Map.of("category", "电价政策", "filename", "电价政策-峰谷分时与尖峰电价.md",
                                "source", "发改价格〔2021〕1093号", "effectiveDate", "2021-07-26")),
                new Document("绿电交易是电证合一，绿证交易只交易环境属性，每张绿证对应 1000 千瓦时。",
                        Map.of("category", "绿电绿证", "filename", "绿电绿证-绿电交易与绿证核发.md",
                                "source", "发改能源〔2023〕1044号", "effectiveDate", "2023-08-03"))
        ));
        tool = new KbSearchTool(vectorStore, properties);
    }

    @Test
    void searchReturnsSnippetsWithSource() {
        String result = tool.searchPowerKb("峰谷分时电价时段怎么划分", "电价政策");
        Assertions.assertTrue(result.contains("知识库检索结果"), result);
        Assertions.assertTrue(result.contains("电价政策"), result);
        Assertions.assertTrue(result.contains("出处"), result);
    }

    @Test
    void searchWithoutCategory() {
        String result = tool.searchPowerKb("绿证一张对应多少电量", null);
        Assertions.assertTrue(result.contains("知识库检索结果") || result.contains("未检索到"), result);
    }

    @Test
    void searchOnEmptyStoreGivesGuidance() {
        VectorStore emptyStore = SimpleVectorStore.builder(new FakeEmbeddingModel(512)).build();
        KbSearchTool emptyTool = new KbSearchTool(emptyStore, properties);
        String result = emptyTool.searchPowerKb("这是什么", null);
        Assertions.assertTrue(result.contains("未检索到"), result);
        Assertions.assertTrue(result.contains("不要编造"), result);
    }
}
