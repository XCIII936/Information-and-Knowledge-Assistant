package lms.ika.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lms.ika.service.RedisService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import jakarta.servlet.http.HttpServletRequest;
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
    @Operation(summary = "获取聊天历史", description = "获取聊天历史记录，普通用户只能查自己的，管理员可按userId查询")
    public Map<String, Object> getChatHistory(
            @RequestParam(value = "userId", required = false) @Parameter(description = "用户ID（管理员专用）") String userId,
            @RequestParam(value = "limit", defaultValue = "50") @Parameter(description = "返回记录数量") int limit,
            HttpServletRequest request) {
        try {
            String role = (String) request.getAttribute("role");
            String currentUserId = request.getAttribute("userId").toString();

            if ("admin".equals(role) && userId != null) {
                currentUserId = userId;
            }

            List<Object> history = redisService.getChatHistory(currentUserId, limit);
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
    @Operation(summary = "清除聊天历史", description = "清除聊天历史，普通用户只能清除自己的，管理员可按userId清除")
    public Map<String, Object> clearChatHistory(
            @RequestParam(value = "userId", required = false) @Parameter(description = "用户ID（管理员专用）") String userId,
            HttpServletRequest request) {
        try {
            String role = (String) request.getAttribute("role");
            String currentUserId = request.getAttribute("userId").toString();

            if ("admin".equals(role) && userId != null) {
                currentUserId = userId;
            }

            redisService.clearChatHistory(currentUserId);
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
