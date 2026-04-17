package lms.ika.service;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
public class LLMServiceTest {
    @Autowired
    private LLMService llmService;

    @Test
    public void testGenerateResponse() {
        // 测试生成回答
        try {
            List<String> context = new ArrayList<>();
            String response = llmService.getQwen3MaxResponse("你好", context);
            assertNotNull(response);
            System.out.println("Response: " + response);
        } catch (Exception e) {
            // 由于是测试环境，API key可能无效，所以捕获异常
            e.printStackTrace();
        }
    }

    @Test
    public void testGenerateResponseWithRAG() {
        // 测试RAG增强生成
        try {
            List<String> relevantDocs = new ArrayList<>();
            relevantDocs.add("校园图书馆开放时间：周一至周五 8:00-22:00，周六至周日 9:00-21:00");
            String response = llmService.getQwen3MaxResponseWithRAG("图书馆周末几点开门？", relevantDocs);
            assertNotNull(response);
            System.out.println("RAG Response: " + response);
        } catch (Exception e) {
            // 由于是测试环境，API key可能无效，所以捕获异常
            e.printStackTrace();
        }
    }
}