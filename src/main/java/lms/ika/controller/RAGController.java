package lms.ika.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lms.ika.model.Document;
import lms.ika.service.DocumentService;
import lms.ika.service.LLMService;
import lms.ika.service.RAGService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import jakarta.servlet.http.HttpServletRequest;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/rag")
@Tag(name = "RAG问答", description = "基于检索文档的增强问答")
public class RAGController {
    @Autowired
    private RAGService ragService;
    @Autowired
    private LLMService llmService;
    @Autowired
    private DocumentService documentService;

    @PostMapping("/chat")
    @Operation(summary = "RAG增强问答", description = "基于检索文档的增强问答，返回回答和来源文档，userId自动从登录Session获取")
    public Map<String, Object> chatWithRAG(
            @Parameter(description = "请求参数: {model: 'qwen3-max', prompt: '问题'}，userId自动获取无需传入") @RequestBody Map<String, Object> request,
            HttpServletRequest httpRequest) {
        String model = (String) request.getOrDefault("model", "qwen3-max");
        String prompt = (String) request.getOrDefault("prompt", "");
        String userId = httpRequest.getAttribute("userId").toString();

        try {
            Map<String, Object> result = ragService.generateAnswerWithSource(model, prompt, userId, llmService);
            Map<String, Object> response = new HashMap<>();
            response.put("code", 200);
            response.put("message", "成功");
            response.put("data", result);
            return response;
        } catch (Exception e) {
            Map<String, Object> response = new HashMap<>();
            response.put("code", 500);
            response.put("message", "生成回答失败：" + e.getMessage());
            return response;
        }
    }

    @PostMapping("/test-search")
    @Operation(summary = "测试文档检索", description = "测试文档检索功能，返回检索到的文档")
    public Map<String, Object> testSearch(
            @Parameter(description = "请求参数: {query: '问题', topK: 3}") @RequestBody Map<String, Object> request) {
        String query = (String) request.getOrDefault("query", "");
        int topK = (int) request.getOrDefault("topK", 3);

        try {
            List<Document> documents = documentService.searchRelevantDocuments(query, topK);

            Map<String, Object> response = new HashMap<>();
            response.put("code", 200);
            response.put("message", "成功");
            response.put("data", documents);
            response.put("count", documents.size());
            return response;
        } catch (Exception e) {
            Map<String, Object> response = new HashMap<>();
            response.put("code", 500);
            response.put("message", "检索失败：" + e.getMessage());
            return response;
        }
    }
}