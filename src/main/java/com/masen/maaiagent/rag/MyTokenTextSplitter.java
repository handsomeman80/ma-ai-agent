package com.masen.maaiagent.rag;

import org.springframework.ai.document.Document;
import org.springframework.ai.transformer.splitter.TokenTextSplitter;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 自定义基于 Token 的切词器。
 * <p>
 * 电力政策文本通常较长且条文之间强相关，采用「较大块 + 较大重叠」策略，避免把一条政策拆断。
 */
@Component
public class MyTokenTextSplitter {

    /**
     * 单个分块的目标 token 数
     */
    private static final int CHUNK_SIZE = 500;

    /**
     * 相邻分块的重叠 token 数（保留上下文，避免条文被截断）
     */
    private static final int CHUNK_OVERLAP = 200;

    /**
     * 小于该长度的分块不再参与向量化
     */
    private static final int MIN_CHUNK_LENGTH = 20;

    private static final int MAX_NUM_CHUNKS = 10_000;

    /**
     * 默认切分策略
     */
    public List<Document> splitDocuments(List<Document> documents) {
        return new TokenTextSplitter().apply(documents);
    }

    /**
     * 面向中文电力文档的切分策略
     */
    public List<Document> splitCustomized(List<Document> documents) {
        TokenTextSplitter splitter =
                new TokenTextSplitter(CHUNK_SIZE, CHUNK_OVERLAP, MIN_CHUNK_LENGTH, MAX_NUM_CHUNKS, true);
        return splitter.apply(documents);
    }
}
