package lms.ika.utils;

import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

@Component
public class VectorUtils {
    @Autowired
    private EmbeddingModel embeddingModel;

    public double[] generateEmbedding(String text) {
        try {
            float[] embedding = embeddingModel.embed(text);
            double[] vector = new double[embedding.length];
            for (int i = 0; i < embedding.length; i++) {
                vector[i] = embedding[i];
            }
            return vector;
        } catch (Exception e) {
            throw new RuntimeException("生成向量异常: " + e.getMessage());
        }
    }

    public double calculateSimilarity(double[] vector1, double[] vector2) {
        if (vector1.length != vector2.length) {
            throw new IllegalArgumentException("向量维度不一致");
        }

        double dotProduct = 0.0;
        double norm1 = 0.0;
        double norm2 = 0.0;

        for (int i = 0; i < vector1.length; i++) {
            dotProduct += vector1[i] * vector2[i];
            norm1 += vector1[i] * vector1[i];
            norm2 += vector2[i] * vector2[i];
        }

        if (norm1 == 0 || norm2 == 0) {
            return 0.0;
        }

        return dotProduct / (Math.sqrt(norm1) * Math.sqrt(norm2));
    }
}
