package com.masen.maaiagent.support;

import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.Embedding;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.embedding.EmbeddingRequest;
import org.springframework.ai.embedding.EmbeddingResponse;

import java.util.ArrayList;
import java.util.List;

/**
 * 测试用的确定性 Embedding 模型。
 * <p>
 * 不调用任何外部 API：把文本按「字符二元组」哈希到固定维度并做 L2 归一化。
 * 共享二元组越多的文本，余弦相似度越高，足以支撑检索链路的自动化断言。
 * <b>仅用于测试，不可用于生产。</b>
 */
public class FakeEmbeddingModel implements EmbeddingModel {

    private final int dimensions;

    public FakeEmbeddingModel(int dimensions) {
        this.dimensions = dimensions;
    }

    @Override
    public EmbeddingResponse call(EmbeddingRequest request) {
        List<Embedding> embeddings = new ArrayList<>();
        List<String> instructions = request.getInstructions();
        for (int i = 0; i < instructions.size(); i++) {
            embeddings.add(new Embedding(vectorize(instructions.get(i)), i));
        }
        return new EmbeddingResponse(embeddings);
    }

    @Override
    public float[] embed(Document document) {
        return vectorize(document.getText());
    }

    @Override
    public int dimensions() {
        return dimensions;
    }

    private float[] vectorize(String text) {
        float[] vector = new float[dimensions];
        if (text == null || text.isBlank()) {
            return vector;
        }
        String normalized = text.replaceAll("\\s+", "");
        for (int i = 0; i < normalized.length(); i++) {
            // 单字符特征
            vector[Math.floorMod(normalized.charAt(i) * 31, dimensions)] += 1.0f;
            // 二元组特征（中文语义近似的主要来源）
            if (i + 1 < normalized.length()) {
                int hash = (normalized.charAt(i) * 131) + normalized.charAt(i + 1);
                vector[Math.floorMod(hash, dimensions)] += 1.5f;
            }
        }
        double norm = 0;
        for (float value : vector) {
            norm += value * value;
        }
        norm = Math.sqrt(norm);
        if (norm > 0) {
            for (int i = 0; i < vector.length; i++) {
                vector[i] = (float) (vector[i] / norm);
            }
        }
        return vector;
    }
}
