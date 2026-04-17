package lms.ika.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lms.ika.model.Document;
import lms.ika.service.DocumentService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/document")
@Tag(name = "文档管理", description = "文档上传、列表和搜索")
public class DocumentController {
    @Autowired
    private DocumentService documentService;

    @PostMapping(value = "/upload", consumes = "multipart/form-data")
    @Operation(summary = "上传文档", description = "点击'Choose File'按钮选择文件上传，支持PDF、Markdown、TXT格式")
    public Map<String, Object> uploadDocument(
            @RequestParam("file") @Parameter(description = "选择要上传的文件", required = true) MultipartFile file,
            @RequestParam(value = "title", required = false) @Parameter(description = "文档标题（可选，默认为文件名）") String title,
            @RequestParam(value = "type", required = false) @Parameter(description = "文档类型: pdf, markdown, txt（可选，自动识别）") String type,
            @RequestParam(value = "userId", defaultValue = "1") @Parameter(description = "用户ID") Long userId) {
        try {
            // 如果未提供标题，使用文件名
            if (title == null || title.isEmpty()) {
                title = file.getOriginalFilename();
            }

            // 如果未提供类型，从文件扩展名自动识别
            if (type == null || type.isEmpty()) {
                String filename = file.getOriginalFilename();
                if (filename != null && filename.contains(".")) {
                    String ext = filename.substring(filename.lastIndexOf(".") + 1).toLowerCase();
                    switch (ext) {
                        case "pdf":
                            type = "pdf";
                            break;
                        case "md":
                        case "markdown":
                            type = "markdown";
                            break;
                        case "txt":
                            type = "txt";
                            break;
                        default:
                            type = "txt";
                    }
                } else {
                    type = "txt";
                }
            }

            Document document = documentService.uploadDocument(file, title, type, userId);
            Map<String, Object> result = new HashMap<>();
            result.put("code", 200);
            result.put("message", "上传成功");
            result.put("data", document);
            return result;
        } catch (Exception e) {
            Map<String, Object> result = new HashMap<>();
            result.put("code", 500);
            result.put("message", "上传失败：" + e.getMessage());
            return result;
        }
    }

    @GetMapping("/list")
    @Operation(summary = "获取文档列表", description = "获取指定用户的文档列表")
    public Map<String, Object> getDocuments(
            @RequestParam(value = "userId", defaultValue = "1") @Parameter(description = "用户ID") Long userId) {
        try {
            List<Document> documents = documentService.getDocumentsByUserId(userId);
            Map<String, Object> result = new HashMap<>();
            result.put("code", 200);
            result.put("message", "获取成功");
            result.put("data", documents);
            return result;
        } catch (Exception e) {
            Map<String, Object> result = new HashMap<>();
            result.put("code", 500);
            result.put("message", "获取失败：" + e.getMessage());
            return result;
        }
    }

    @GetMapping("/search")
    @Operation(summary = "搜索文档", description = "根据查询文本搜索相关文档")
    public Map<String, Object> searchDocuments(
            @RequestParam("query") @Parameter(description = "查询文本") String query,
            @RequestParam(value = "topK", defaultValue = "3") @Parameter(description = "返回结果数量") int topK) {
        try {
            List<Document> documents = documentService.searchRelevantDocuments(query, topK);
            Map<String, Object> result = new HashMap<>();
            result.put("code", 200);
            result.put("message", "搜索成功");
            result.put("data", documents);
            return result;
        } catch (Exception e) {
            Map<String, Object> result = new HashMap<>();
            result.put("code", 500);
            result.put("message", "搜索失败：" + e.getMessage());
            return result;
        }
    }
}