package com.masen.maaiagent.rag;

import jakarta.annotation.Resource;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.ai.document.Document;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.List;

/**
 * 电力知识库文档加载器测试（离线用例，不调用大模型）。
 */
@SpringBootTest
class PowerKbDocumentLoaderTest {

    @Resource
    private PowerKbDocumentLoader powerKbDocumentLoader;

    @Test
    void loadMarkdowns() {
        List<Document> documents = powerKbDocumentLoader.loadMarkdowns();

        Assertions.assertNotNull(documents);
        Assertions.assertFalse(documents.isEmpty(), "知识库文档不应为空");
        Assertions.assertTrue(documents.size() >= 50,
                "按 --- 切分后每个问答应成为独立知识片段，当前仅 " + documents.size() + " 个");

        // 每个片段都必须带分类元信息
        Assertions.assertTrue(documents.stream()
                        .allMatch(document -> document.getMetadata().containsKey(PowerKbMetadata.CATEGORY)),
                "每个知识片段都应包含 category 元信息");
        Assertions.assertTrue(documents.stream()
                        .allMatch(document -> document.getMetadata().containsKey(PowerKbMetadata.FILENAME)),
                "每个知识片段都应包含 filename 元信息");
        Assertions.assertTrue(documents.stream().noneMatch(document -> document.getText().isBlank()),
                "知识片段正文不应为空");

        // 分类应覆盖电力业务主要领域
        List<String> categories = documents.stream()
                .map(document -> String.valueOf(document.getMetadata().get(PowerKbMetadata.CATEGORY)))
                .distinct()
                .toList();
        Assertions.assertTrue(categories.size() >= 5, "知识库应覆盖至少 5 个分类，当前为：" + categories);
    }
}
