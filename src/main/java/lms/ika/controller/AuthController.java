package lms.ika.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lms.ika.model.User;
import lms.ika.service.RedisService;
import lms.ika.service.UserService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/auth")
@Tag(name = "用户认证", description = "用户登录、注册、注销")
public class AuthController {
    @Autowired
    private UserService userService;
    @Autowired
    private RedisService redisService;

    @PostMapping("/register")
    @Operation(summary = "用户注册", description = "注册新用户")
    public Map<String, Object> register(@RequestBody Map<String, String> request) {
        Map<String, Object> result = new HashMap<>();
        try {
            String username = request.get("username");
            String password = request.get("password");
            String role = request.getOrDefault("role", "student");

            if (username == null || username.isEmpty() || password == null || password.isEmpty()) {
                result.put("code", 400);
                result.put("message", "用户名和密码不能为空");
                return result;
            }

            User user = userService.register(username, password, role);

            result.put("code", 200);
            result.put("message", "注册成功");
            Map<String, Object> data = new HashMap<>();
            data.put("userId", user.getId());
            data.put("username", user.getUsername());
            data.put("role", user.getRole());
            result.put("data", data);
        } catch (RuntimeException e) {
            result.put("code", 400);
            result.put("message", e.getMessage());
        } catch (Exception e) {
            result.put("code", 500);
            result.put("message", "注册失败：" + e.getMessage());
        }
        return result;
    }

    @PostMapping("/login")
    @Operation(summary = "用户登录", description = "用户登录并创建Session")
    public Map<String, Object> login(@RequestBody Map<String, String> request, HttpServletResponse response) {
        Map<String, Object> result = new HashMap<>();
        try {
            String username = request.get("username");
            String password = request.get("password");

            if (username == null || username.isEmpty() || password == null || password.isEmpty()) {
                result.put("code", 400);
                result.put("message", "用户名和密码不能为空");
                return result;
            }

            boolean authenticated = userService.authenticate(username, password);
            if (!authenticated) {
                result.put("code", 401);
                result.put("message", "用户名或密码错误");
                return result;
            }

            User user = userService.findByUsername(username);
            String sessionId = UUID.randomUUID().toString();

            redisService.saveLoginStatus(sessionId, user.getId(), user.getUsername(), user.getRole());

            Cookie sessionCookie = new Cookie("SESSION_ID", sessionId);
            sessionCookie.setPath("/");
            sessionCookie.setMaxAge(24 * 60 * 60);
            sessionCookie.setHttpOnly(true);
            response.addCookie(sessionCookie);

            result.put("code", 200);
            result.put("message", "登录成功");
            Map<String, Object> data = new HashMap<>();
            data.put("sessionId", sessionId);
            data.put("userId", user.getId());
            data.put("username", user.getUsername());
            data.put("role", user.getRole());
            result.put("data", data);
        } catch (Exception e) {
            result.put("code", 500);
            result.put("message", "登录失败：" + e.getMessage());
        }
        return result;
    }

    @PostMapping("/logout")
    @Operation(summary = "用户注销", description = "注销当前用户")
    public Map<String, Object> logout(HttpServletRequest request, HttpServletResponse response) {
        Map<String, Object> result = new HashMap<>();
        try {
            String sessionId = getSessionId(request);
            if (sessionId != null) {
                redisService.deleteSession(sessionId);
            }

            Cookie sessionCookie = new Cookie("SESSION_ID", null);
            sessionCookie.setPath("/");
            sessionCookie.setMaxAge(0);
            response.addCookie(sessionCookie);

            result.put("code", 200);
            result.put("message", "注销成功");
        } catch (Exception e) {
            result.put("code", 500);
            result.put("message", "注销失败：" + e.getMessage());
        }
        return result;
    }

    @GetMapping("/current-user")
    @Operation(summary = "获取当前用户", description = "获取当前登录用户信息")
    public Map<String, Object> getCurrentUser(HttpServletRequest request) {
        Map<String, Object> result = new HashMap<>();
        try {
            String sessionId = getSessionId(request);
            if (sessionId == null) {
                result.put("code", 401);
                result.put("message", "未登录");
                return result;
            }

            Map<String, Object> loginStatus = redisService.getLoginStatus(sessionId);
            if (loginStatus == null) {
                result.put("code", 401);
                result.put("message", "登录已过期");
                return result;
            }

            result.put("code", 200);
            result.put("message", "获取成功");
            result.put("data", loginStatus);
        } catch (Exception e) {
            result.put("code", 500);
            result.put("message", "获取失败：" + e.getMessage());
        }
        return result;
    }

    private String getSessionId(HttpServletRequest request) {
        Cookie[] cookies = request.getCookies();
        if (cookies != null) {
            for (Cookie cookie : cookies) {
                if ("SESSION_ID".equals(cookie.getName())) {
                    return cookie.getValue();
                }
            }
        }
        return null;
    }
}
