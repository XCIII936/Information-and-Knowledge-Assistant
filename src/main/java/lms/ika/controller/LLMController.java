package lms.ika.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lms.ika.service.LLMService;
import lms.ika.service.RedisService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.servlet.http.HttpServletRequest;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/llm")
@Tag(name = "大模型问答", description = "调用大模型进行问答")
public class LLMController {
    @Autowired
    private LLMService llmService;
    @Autowired
    private RedisService redisService;

    @PostMapping("/chat")
    @Operation(summary = "普通问答", description = "调用大模型进行普通问答，支持qwen3-max和deepseek-v3.2模型，userId自动从登录Session获取")
    public Map<String, Object> chat(
            @Parameter(description = "请求参数: {model: 'qwen3-max', prompt: '你好'}，userId自动获取无需传入") @RequestBody Map<String, Object> request,
            HttpServletRequest httpRequest) {
        String model = (String) request.getOrDefault("model", "qwen3-max");
        String prompt = (String) request.getOrDefault("prompt", "你好");
        String userId = httpRequest.getAttribute("userId").toString();

        List<Object> historyList = redisService.getChatHistory(userId, 10);
        List<String> history = new java.util.ArrayList<>();
        for (Object obj : historyList) {
            history.add(obj.toString());
        }

        try {
            String response;
            if (model.equals("qwen3-max")) {
                response = llmService.getQwen3MaxResponse(prompt, history);
            } else if (model.equals("deepseek-v3.2")) {
                response = llmService.getDeepseekV32Response(prompt, history);
            } else {
                response = "不支持的模型: " + model;
            }

            redisService.saveChatHistory(userId, prompt);
            redisService.saveChatHistory(userId, response);

            Map<String, Object> result = new HashMap<>();
            result.put("code", 200);
            result.put("message", "成功");
            result.put("data", response);
            return result;
        } catch (Exception e) {
            Map<String, Object> result = new HashMap<>();
            result.put("code", 500);
            result.put("message", "生成回答失败：" + e.getMessage());
            return result;
        }
    }
}