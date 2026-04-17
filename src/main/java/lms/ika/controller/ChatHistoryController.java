package lms.ika.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lms.ika.service.RedisService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/chat-history")
@Tag(name = "聊天历史", description = "聊天历史查询和管理")
public class ChatHistoryController {
    @Autowired
    private RedisService redisService;

    @GetMapping("/list")
    @Operation(summary = "获取聊天历史", description = "获取指定用户的聊天历史记录")
    public Map<String, Object> getChatHistory(
            @RequestParam(value = "userId", defaultValue = "test-user") @Parameter(description = "用户ID") String userId,
            @RequestParam(value = "limit", defaultValue = "50") @Parameter(description = "返回记录数量") int limit) {
        try {
            List<Object> history = redisService.getChatHistory(userId, limit);
            Map<String, Object> result = new HashMap<>();
            result.put("code", 200);
            result.put("message", "获取成功");
            result.put("data", history);
            return result;
        } catch (Exception e) {
            Map<String, Object> result = new HashMap<>();
            result.put("code", 500);
            result.put("message", "获取失败：" + e.getMessage());
            return result;
        }
    }

    @DeleteMapping("/clear")
    @Operation(summary = "清除聊天历史", description = "清除指定用户的聊天历史")
    public Map<String, Object> clearChatHistory(
            @RequestParam(value = "userId", defaultValue = "test-user") @Parameter(description = "用户ID") String userId) {
        try {
            redisService.clearChatHistory(userId);
            Map<String, Object> result = new HashMap<>();
            result.put("code", 200);
            result.put("message", "清除成功");
            return result;
        } catch (Exception e) {
            Map<String, Object> result = new HashMap<>();
            result.put("code", 500);
            result.put("message", "清除失败：" + e.getMessage());
            return result;
        }
    }
}