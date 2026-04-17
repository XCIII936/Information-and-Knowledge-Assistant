package lms.ika.service;

import lms.ika.model.User;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
public class UserServiceTest {
    @Autowired
    private UserService userService;

    @Test
    public void testAuthenticate() {
        // 测试用户认证
        boolean result = userService.authenticate("admin", "admin123");
        assertTrue(result);
    }

    @Test
    public void testFindByUsername() {
        // 测试根据用户名查找用户
        User user = userService.findByUsername("admin");
        assertNotNull(user);
        assertEquals("admin", user.getUsername());
    }

    @Test
    public void testSave() {
        // 测试保存用户
        User user = new User();
        user.setUsername("testuser");
        user.setPassword("test123");
        user.setRole("student");
        user.setEmail("test@example.com");
        user.setPhone("13800138000");
        user.setStatus(1);
        
        userService.save(user);
        User savedUser = userService.findByUsername("testuser");
        assertNotNull(savedUser);
        assertEquals("testuser", savedUser.getUsername());
    }
}