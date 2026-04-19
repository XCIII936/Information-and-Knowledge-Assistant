package lms.ika.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

@Service
public class RedisService {
    @Autowired
    private RedisTemplate<String, Object> redisTemplate;

    private final ObjectMapper objectMapper = new ObjectMapper();

    // Session管理
    public void saveSession(String sessionId, Map<String, Object> sessionData) {
        String key = "session:" + sessionId;
        try {
            String sessionJson = objectMapper.writeValueAsString(sessionData);
            redisTemplate.opsForValue().set(key, sessionJson);
            redisTemplate.expire(key, 24, TimeUnit.HOURS);
        } catch (Exception e) {
            throw new RuntimeException("保存Session失败: " + e.getMessage());
        }
    }

    @SuppressWarnings("unchecked")
    public Map<String, Object> getSession(String sessionId) {
        String key = "session:" + sessionId;
        try {
            Object value = redisTemplate.opsForValue().get(key);
            if (value != null) {
                return objectMapper.readValue(value.toString(), Map.class);
            }
            return null;
        } catch (Exception e) {
            return null;
        }
    }

    public void deleteSession(String sessionId) {
        String key = "session:" + sessionId;
        redisTemplate.delete(key);
    }

    public void saveLoginStatus(String sessionId, Long userId, String username, String role) {
        String key = "session:login:" + sessionId;
        try {
            Map<String, Object> loginInfo = new java.util.HashMap<>();
            loginInfo.put("userId", userId);
            loginInfo.put("username", username);
            loginInfo.put("role", role);
            loginInfo.put("loginTime", System.currentTimeMillis());
            String loginJson = objectMapper.writeValueAsString(loginInfo);
            redisTemplate.opsForValue().set(key, loginJson);
            redisTemplate.expire(key, 24, TimeUnit.HOURS);
        } catch (Exception e) {
            throw new RuntimeException("保存登录状态失败: " + e.getMessage());
        }
    }

    @SuppressWarnings("unchecked")
    public Map<String, Object> getLoginStatus(String sessionId) {
        String key = "session:login:" + sessionId;
        try {
            Object value = redisTemplate.opsForValue().get(key);
            if (value != null) {
                return objectMapper.readValue(value.toString(), Map.class);
            }
            return null;
        } catch (Exception e) {
            return null;
        }
    }

    // 聊天记忆相关操作
    public void saveChatHistory(String userId, String message) {
        String key = "chat:history:" + userId;
        redisTemplate.opsForList().rightPush(key, message);
        redisTemplate.expire(key, 7, TimeUnit.DAYS);
    }

    public List<Object> getChatHistory(String userId, int limit) {
        String key = "chat:history:" + userId;
        return redisTemplate.opsForList().range(key, 0, limit - 1);
    }

    public void clearChatHistory(String userId) {
        String key = "chat:history:" + userId;
        redisTemplate.delete(key);
    }

    // 向量存储相关操作
    public void saveDocumentVector(String docId, double[] vector) {
        String key = "vector:doc:" + docId;
        try {
            String vectorJson = objectMapper.writeValueAsString(vector);
            redisTemplate.opsForValue().set(key, vectorJson);
            redisTemplate.expire(key, 30, TimeUnit.DAYS);
        } catch (Exception e) {
            throw new RuntimeException("保存文档向量失败: " + e.getMessage());
        }
    }

    public double[] getDocumentVector(String docId) {
        String key = "vector:doc:" + docId;
        try {
            Object value = redisTemplate.opsForValue().get(key);
            if (value != null) {
                return objectMapper.readValue(value.toString(), double[].class);
            }
            return null;
        } catch (Exception e) {
            return null;
        }
    }

    public void deleteDocumentVector(String docId) {
        String key = "vector:doc:" + docId;
        redisTemplate.delete(key);
    }
}