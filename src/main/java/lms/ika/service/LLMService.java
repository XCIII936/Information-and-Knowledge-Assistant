package lms.ika.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
public class LLMService {
    @Value("${dashscope.api-key}")
    private String apiKey;

    @Value("${dashscope.base-url}")
    private String baseUrl;

    @Value("${dashscope.models.qwen3-max}")
    private String qwen3MaxModel;

    @Value("${dashscope.models.deepseek-v32}")
    private String deepseekV32Model;

    private final RestTemplate restTemplate = new RestTemplate();
    private final ObjectMapper objectMapper = new ObjectMapper();

    public String   generateResponse(String model, String prompt, List<String> context) {
        String url = baseUrl + "/chat/completions";

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.set("Authorization", "Bearer " + apiKey);

        List<Map<String, String>> messages = new ArrayList<>();

        if (context != null && !context.isEmpty()) {
            for (String msg : context) {
                Map<String, String> message = new HashMap<>();
                message.put("role", "user");
                message.put("content", msg);
                messages.add(message);
            }
        }

        Map<String, String> userMessage = new HashMap<>();
        userMessage.put("role", "user");
        userMessage.put("content", prompt);
        messages.add(userMessage);

        Map<String, Object> requestBody = new HashMap<>();
        requestBody.put("model", model);
        requestBody.put("messages", messages);
        requestBody.put("temperature", 0.7);
        requestBody.put("max_tokens", 2000);

        HttpEntity<Map<String, Object>> entity = new HttpEntity<>(requestBody, headers);

        try {
            ResponseEntity<String> response = restTemplate.exchange(url, HttpMethod.POST, entity, String.class);

            if (response.getStatusCode() == HttpStatus.OK) {
                JsonNode jsonNode = objectMapper.readTree(response.getBody());
                JsonNode choices = jsonNode.get("choices");
                if (choices != null && choices.isArray() && choices.size() > 0) {
                    return choices.get(0).get("message").get("content").asText();
                }
            }
            return "调用大模型API失败，响应码: " + response.getStatusCode();
        } catch (Exception e) {
            return "调用大模型API异常: " + e.getMessage();
        }
    }

    public String generateResponseWithRAG(String model, String prompt, List<String> relevantDocs) {
        return generateResponseWithRAGAndHistory(model, prompt, relevantDocs, null);
    }

    public String generateResponseWithRAGAndHistory(String model, String prompt, List<String> relevantDocs, List<String> chatHistory) {
        String url = baseUrl + "/chat/completions";

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.set("Authorization", "Bearer " + apiKey);

        StringBuilder contextBuilder = new StringBuilder();
        contextBuilder.append("请根据以下参考文档回答问题。如果参考文档中没有相关信息，请明确说明。\n\n");
        contextBuilder.append("参考文档：\n");

        if (relevantDocs != null && !relevantDocs.isEmpty()) {
            for (int i = 0; i < relevantDocs.size(); i++) {
                contextBuilder.append("文档").append(i + 1).append(": ").append(relevantDocs.get(i)).append("\n\n");
            }
        } else {
            contextBuilder.append("暂无参考文档\n\n");
        }

        List<Map<String, String>> messages = new ArrayList<>();

        Map<String, String> systemMessage = new HashMap<>();
        systemMessage.put("role", "system");
        systemMessage.put("content", contextBuilder.toString());
        messages.add(systemMessage);

        if (chatHistory != null && !chatHistory.isEmpty()) {
            for (int i = 0; i < chatHistory.size(); i++) {
                Map<String, String> historyMessage = new HashMap<>();
                historyMessage.put("role", i % 2 == 0 ? "user" : "assistant");
                historyMessage.put("content", chatHistory.get(i));
                messages.add(historyMessage);
            }
        }

        Map<String, String> userMessage = new HashMap<>();
        userMessage.put("role", "user");
        userMessage.put("content", prompt);
        messages.add(userMessage);

        Map<String, Object> requestBody = new HashMap<>();
        requestBody.put("model", model);
        requestBody.put("messages", messages);
        requestBody.put("temperature", 0.7);
        requestBody.put("max_tokens", 2000);

        HttpEntity<Map<String, Object>> entity = new HttpEntity<>(requestBody, headers);

        try {
            ResponseEntity<String> response = restTemplate.exchange(url, HttpMethod.POST, entity, String.class);

            if (response.getStatusCode() == HttpStatus.OK) {
                JsonNode jsonNode = objectMapper.readTree(response.getBody());
                JsonNode choices = jsonNode.get("choices");
                if (choices != null && choices.isArray() && choices.size() > 0) {
                    return choices.get(0).get("message").get("content").asText();
                }
            }
            return "调用大模型API失败，响应码: " + response.getStatusCode();
        } catch (Exception e) {
            return "调用大模型API异常: " + e.getMessage();
        }
    }

    public String getQwen3MaxResponse(String prompt, List<String> context) {
        return generateResponse(qwen3MaxModel, prompt, context);
    }

    public String getDeepseekV32Response(String prompt, List<String> context) {
        return generateResponse(deepseekV32Model, prompt, context);
    }

    public String getQwen3MaxResponseWithRAG(String prompt, List<String> relevantDocs) {
        return generateResponseWithRAG(qwen3MaxModel, prompt, relevantDocs);
    }

    public String getDeepseekV32ResponseWithRAG(String prompt, List<String> relevantDocs) {
        return generateResponseWithRAG(deepseekV32Model, prompt, relevantDocs);
    }
}