package lms.ika.service;

import lms.ika.model.Document;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;

import java.io.IOException;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
public class DocumentServiceTest {
    @Autowired
    private DocumentService documentService;

    @Test
    public void testUploadDocument() throws IOException {
        // 测试上传文档
        MockMultipartFile file = new MockMultipartFile(
                "test.md",
                "test.md",
                "text/markdown",
                "# 测试文档\n这是一个测试文档".getBytes());

        Document document = documentService.uploadDocument(file, "测试文档", "markdown", 1L);
        assertNotNull(document);
        assertEquals("测试文档", document.getTitle());
        assertEquals("markdown", document.getType());
    }

    @Test
    public void testSearchRelevantDocuments() {
        // 测试搜索相关文档
        List<Document> documents = documentService.searchRelevantDocuments("测试", 3);
        assertNotNull(documents);
    }

    @Test
    public void testGetDocumentsByUserId() {
        // 测试根据用户ID获取文档
        List<Document> documents = documentService.getDocumentsByUserId(1L);
        assertNotNull(documents);
    }
}