package com.masen.maaiagent.rag;

import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.document.Document;
import org.springframework.ai.reader.markdown.MarkdownDocumentReader;
import org.springframework.ai.reader.markdown.config.MarkdownDocumentReaderConfig;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.ResourcePatternResolver;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 电力行业知识库文档加载器。
 * <p>
 * 约定：
 * <ul>
 *     <li>文件位置：{@code classpath:document/*.md}</li>
 *     <li>文件命名：{@code 分类-主题.md}，第一个 {@code -} 前为分类</li>
 *     <li>文件头部用引用块声明元信息：{@code > 来源：...}、{@code > 生效日期：yyyy-MM-dd}、
 *         {@code > 适用范围：...}、{@code > 文档类型：qa|policy}</li>
 *     <li>正文中「问 / 答」之间用 {@code ---} 分隔，Markdown 阅读器会据此切分为独立知识片段</li>
 * </ul>
 */
@Component
@Slf4j
public class PowerKbDocumentLoader {

    private static final String LOCATION_PATTERN = "classpath:document/*.md";

    private static final String DEFAULT_CATEGORY = "综合";

    private static final Pattern SOURCE_PATTERN = Pattern.compile("^>\\s*来源[:：]\\s*(.+)$", Pattern.MULTILINE);

    private static final Pattern EFFECTIVE_DATE_PATTERN =
            Pattern.compile("^>\\s*生效日期[:：]\\s*(\\d{4}-\\d{2}-\\d{2})", Pattern.MULTILINE);

    private static final Pattern SCOPE_PATTERN = Pattern.compile("^>\\s*适用范围[:：]\\s*(.+)$", Pattern.MULTILINE);

    private static final Pattern DOC_TYPE_PATTERN = Pattern.compile("^>\\s*文档类型[:：]\\s*(\\w+)$", Pattern.MULTILINE);

    private final ResourcePatternResolver resourcePatternResolver;

    public PowerKbDocumentLoader(ResourcePatternResolver resourcePatternResolver) {
        this.resourcePatternResolver = resourcePatternResolver;
    }

    /**
     * 加载并解析全部 Markdown 知识文档。
     *
     * @return 知识片段列表，解析失败的文档会被跳过并记录日志
     */
    public List<Document> loadMarkdowns() {
        List<Document> allDocuments = new ArrayList<>();
        Resource[] resources;
        try {
            resources = resourcePatternResolver.getResources(LOCATION_PATTERN);
        } catch (Exception e) {
            log.error("电力知识库目录扫描失败：{}", LOCATION_PATTERN, e);
            return allDocuments;
        }
        if (resources.length == 0) {
            log.warn("电力知识库为空：{} 下没有 Markdown 文件", LOCATION_PATTERN);
            return allDocuments;
        }
        // 排序保证每次构建顺序稳定，便于比对检索结果
        Arrays.sort(resources, Comparator.comparing(resource -> Optional.ofNullable(resource.getFilename()).orElse("")));

        for (Resource resource : resources) {
            String filename = Optional.ofNullable(resource.getFilename()).orElse("unknown.md");
            String category = resolveCategory(filename);
            try {
                String raw = resource.getContentAsString(StandardCharsets.UTF_8);
                Map<String, Object> baseMetadata = new HashMap<>();
                baseMetadata.put(PowerKbMetadata.FILENAME, filename);
                baseMetadata.put(PowerKbMetadata.CATEGORY, category);
                baseMetadata.put(PowerKbMetadata.DOC_TYPE, resolveDocType(raw));
                putIfPresent(baseMetadata, PowerKbMetadata.SOURCE, findFirst(raw, SOURCE_PATTERN));
                putIfPresent(baseMetadata, PowerKbMetadata.EFFECTIVE_DATE, findFirst(raw, EFFECTIVE_DATE_PATTERN));
                putIfPresent(baseMetadata, PowerKbMetadata.SCOPE, findFirst(raw, SCOPE_PATTERN));

                MarkdownDocumentReaderConfig config = MarkdownDocumentReaderConfig.builder()
                        .withHorizontalRuleCreateDocument(true)
                        .withIncludeCodeBlock(false)
                        .withIncludeBlockquote(true)
                        .withAdditionalMetadata(baseMetadata)
                        .build();
                List<Document> documents = new MarkdownDocumentReader(resource, config).get();

                List<Document> withMetadata = new ArrayList<>(documents.size());
                for (Document document : documents) {
                    withMetadata.add(rebuild(document, baseMetadata));
                }
                allDocuments.addAll(withMetadata);
                log.info("知识库文档加载完成：{}，分类={}，片段数={}", filename, category, withMetadata.size());
            } catch (Exception e) {
                log.warn("知识库文档解析失败，已跳过：{}", filename, e);
            }
        }
        log.info("电力知识库加载汇总：{} 个文件，{} 个知识片段", resources.length, allDocuments.size());
        return allDocuments;
    }

    /**
     * 从文件名解析分类，例如 {@code 电价政策-峰谷分时.md} → {@code 电价政策}。
     */
    private String resolveCategory(String filename) {
        int separator = filename.indexOf('-');
        if (separator <= 0) {
            log.warn("知识库文件名不符合「分类-主题.md」约定，归入默认分类：{}", filename);
            return DEFAULT_CATEGORY;
        }
        return filename.substring(0, separator).trim();
    }

    private String resolveDocType(String raw) {
        String docType = findFirst(raw, DOC_TYPE_PATTERN);
        return docType == null ? PowerKbMetadata.DOC_TYPE_QA : docType;
    }

    private String findFirst(String text, Pattern pattern) {
        Matcher matcher = pattern.matcher(text);
        return matcher.find() ? matcher.group(1).trim() : null;
    }

    private void putIfPresent(Map<String, Object> metadata, String key, String value) {
        if (value != null && !value.isBlank()) {
            metadata.put(key, value);
        }
    }

    /**
     * 合并元信息后重建文档（Document 的元数据在部分实现中不可变，统一重建更安全）。
     */
    private Document rebuild(Document document, Map<String, Object> baseMetadata) {
        Map<String, Object> metadata = new HashMap<>(baseMetadata);
        metadata.putAll(document.getMetadata());
        metadata.put(PowerKbMetadata.FILENAME,
                document.getMetadata().getOrDefault(PowerKbMetadata.FILENAME, baseMetadata.get(PowerKbMetadata.FILENAME)));
        metadata.put(PowerKbMetadata.CATEGORY,
                document.getMetadata().getOrDefault(PowerKbMetadata.CATEGORY, baseMetadata.get(PowerKbMetadata.CATEGORY)));
        metadata.put(PowerKbMetadata.DOC_TYPE,
                document.getMetadata().getOrDefault(PowerKbMetadata.DOC_TYPE, baseMetadata.get(PowerKbMetadata.DOC_TYPE)));
        return Document.builder()
                .id(document.getId())
                .text(document.getText())
                .metadata(metadata)
                .build();
    }
}
