package lms.ika.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import lms.ika.dao.DocumentDao;
import lms.ika.dao.DocumentMetadataDao;
import lms.ika.model.Document;
import lms.ika.model.DocumentMetadata;
import lms.ika.utils.VectorUtils;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Service
public class DocumentService {
    private static final Logger log = LoggerFactory.getLogger(DocumentService.class);

    @Autowired
    private DocumentDao documentDao;
    @Autowired
    private DocumentMetadataDao documentMetadataDao;
    @Autowired
    private RedisService redisService;
    @Autowired
    private VectorUtils vectorUtils;
    @Autowired
    private LLMService llmService;

    private final String UPLOAD_DIR = System.getProperty("user.dir") + File.separator + "uploads" + File.separator;
    private static final int CHUNK_SIZE = 500;

    public Document uploadDocument(MultipartFile file, String title, String type, Long userId) throws IOException {
        // 创建上传目录
        File uploadDir = new File(UPLOAD_DIR);
        if (!uploadDir.exists()) {
            uploadDir.mkdirs();
        }

        // 保存文件
        String fileName = System.currentTimeMillis() + "_" + file.getOriginalFilename();
        File dest = new File(uploadDir, fileName);
        file.transferTo(dest);

        // 读取文件内容
        String content = readFileContent(dest, type);

        // 创建文档记录
        Document document = new Document();
        document.setTitle(title);
        document.setContent(content);
        document.setType(type);
        document.setPath(dest.getAbsolutePath());
        document.setUserId(userId);
        document.setCreateTime(LocalDateTime.now());
        document.setUpdateTime(LocalDateTime.now());
        document.setStatus(0);

        // 保存到数据库
        documentDao.insert(document);

        // 处理文档，生成向量
        processDocument(document);

        return document;
    }

    private String readFileContent(File file, String type) throws IOException {
        switch (type.toLowerCase()) {
            case "pdf":
                return readPdfContent(file);
            case "markdown":
            case "md":
                return readMarkdownContent(file);
            case "txt":
                return readTextContent(file);
            default:
                return readTextContent(file);
        }
    }

    private String readPdfContent(File file) throws IOException {
        try (PDDocument document = PDDocument.load(file)) {
            PDFTextStripper stripper = new PDFTextStripper();
            return stripper.getText(document);
        }
    }

    private String readMarkdownContent(File file) throws IOException {
        return Files.readString(file.toPath());
    }

    private String readTextContent(File file) throws IOException {
        return Files.readString(file.toPath());
    }

    private void processDocument(Document document) {
        try {
            log.info("开始处理文档: {}", document.getTitle());

            String content = document.getContent();
            List<String> chunks = splitIntoChunks(content);
            log.info("文档被分成 {} 个块", chunks.size());

            List<String> chunkVectorIds = new ArrayList<>();
            for (int i = 0; i < chunks.size(); i++) {
                String chunkVectorId = "doc_" + document.getId() + "_chunk_" + i;
                double[] chunkVector = vectorUtils.generateEmbedding(chunks.get(i));
                redisService.saveDocumentVector(chunkVectorId, chunkVector);
                chunkVectorIds.add(chunkVectorId);
                log.info("已生成块 {} 的向量: {}", i, chunkVectorId);
            }

            document.setVectorId(String.join(",", chunkVectorIds));
            document.setStatus(1);
            document.setUpdateTime(LocalDateTime.now());
            documentDao.updateById(document);

            extractAndSaveMetadata(document);

            log.info("文档处理完成: {}", document.getTitle());
        } catch (Exception e) {
            log.error("文档处理失败", e);
            document.setStatus(2);
            document.setUpdateTime(LocalDateTime.now());
            documentDao.updateById(document);
        }
    }

    private void extractAndSaveMetadata(Document document) {
        try {
            log.info("开始提取文档元数据: {}", document.getTitle());

            String prompt = String.format(
                    "请分析以下文档内容，提取元数据信息。以JSON格式返回，不要包含其他内容。\n\n" +
                            "**重要规则**：\n" +
                            "1. 如果文档是班级花名册（docType=class_roster），subject 必须使用文件名中的班级名称，而不是内容中的班级名\n" +
                            "2. 文件名是：%s\n" +
                            "3. recordCount 是文档中实际记录的数量（如学生人数、条目数等）\n\n" +
                            "返回格式：\n" +
                            "{\n" +
                            "  \"docType\": \"文档类型（class_roster-班级花名册, knowledge-专业知识, course-课程资料, notice-通知等）\",\n" +
                            "  \"subject\": \"主题（班级花名册用文件名中的班级名，如'三年一班'；专业知识用学科名，如'计算机网络'）\",\n" +
                            "  \"recordCount\": 记录数量（数字类型，如学生人数、章节数等）,\n" +
                            "  \"keywords\": \"关键词1,关键词2,关键词3\",\n" +
                            "  \"summary\": \"文档摘要（100字以内）\"\n" +
                            "}\n\n" +
                            "文档内容：\n%s",
                    document.getTitle(),
                    document.getContent().substring(0, Math.min(2000, document.getContent().length())));

            String metadataJson = llmService.generateResponseWithRAG("qwen3-max", prompt, new ArrayList<>());
            log.info("LLM返回的元数据: {}", metadataJson);

            Map<String, Object> metadataMap = parseMetadataJson(metadataJson);

            DocumentMetadata metadata = new DocumentMetadata();
            metadata.setDocumentId(document.getId());
            metadata.setDocType((String) metadataMap.getOrDefault("docType", "unknown"));
            metadata.setSubject((String) metadataMap.getOrDefault("subject", ""));
            metadata.setTitle(document.getTitle());
            metadata.setRecordCount(
                    metadataMap.get("recordCount") != null ? ((Number) metadataMap.get("recordCount")).intValue() : 0);
            metadata.setKeywords((String) metadataMap.getOrDefault("keywords", ""));
            metadata.setSummary((String) metadataMap.getOrDefault("summary", ""));
            metadata.setCreateTime(LocalDateTime.now());

            documentMetadataDao.insert(metadata);
            log.info("文档元数据保存成功: {}", metadata.getDocType());
        } catch (Exception e) {
            log.error("提取文档元数据失败", e);
        }
    }

    private Map<String, Object> parseMetadataJson(String json) {
        Map<String, Object> result = new java.util.HashMap<>();
        try {
            json = json.replaceAll("```json\\s*", "").replaceAll("```\\s*", "").trim();

            com.fasterxml.jackson.databind.ObjectMapper mapper = new com.fasterxml.jackson.databind.ObjectMapper();
            com.fasterxml.jackson.databind.JsonNode node = mapper.readTree(json);

            if (node.has("docType"))
                result.put("docType", node.get("docType").asText());
            if (node.has("subject"))
                result.put("subject", node.get("subject").asText());
            if (node.has("recordCount"))
                result.put("recordCount", node.get("recordCount").asInt());
            if (node.has("keywords"))
                result.put("keywords", node.get("keywords").asText());
            if (node.has("summary"))
                result.put("summary", node.get("summary").asText());
        } catch (Exception e) {
            log.error("解析元数据JSON失败: {}", json, e);
        }
        return result;
    }

    private List<String> splitIntoChunks(String content) {
        List<String> chunks = new ArrayList<>();
        if (content == null || content.isEmpty()) {
            return chunks;
        }

        String[] lines = content.split("\n");
        StringBuilder currentChunk = new StringBuilder();

        for (String line : lines) {
            if (currentChunk.length() + line.length() > CHUNK_SIZE && currentChunk.length() > 0) {
                chunks.add(currentChunk.toString().trim());
                currentChunk = new StringBuilder();
            }
            currentChunk.append(line).append("\n");
        }

        if (currentChunk.length() > 0) {
            chunks.add(currentChunk.toString().trim());
        }

        return chunks;
    }

    public List<Document> searchRelevantDocuments(String query, int topK) {
        try {
            log.info("开始搜索相关文档，查询: {}", query);

            double[] queryVector = vectorUtils.generateEmbedding(query);
            log.info("查询向量生成成功，维度: {}", queryVector.length);

            QueryWrapper<Document> queryWrapper = new QueryWrapper<>();
            queryWrapper.eq("status", 1);
            List<Document> documents = documentDao.selectList(queryWrapper);

            log.info("找到 {} 个已处理的文档", documents.size());

            if (documents.isEmpty()) {
                log.warn("没有找到已处理的文档，请确认文档上传并处理成功");
                return new ArrayList<>();
            }

            List<ChunkScore> chunkScores = new ArrayList<>();

            for (Document doc : documents) {
                log.info("处理文档: {} (ID: {}, vectorId: {})", doc.getTitle(), doc.getId(), doc.getVectorId());

                if (doc.getVectorId() != null && !doc.getVectorId().isEmpty()) {
                    String[] vectorIds = doc.getVectorId().split(",");
                    log.info("文档 {} 有 {} 个向量块", doc.getTitle(), vectorIds.length);

                    for (String vectorId : vectorIds) {
                        double[] chunkVector = redisService.getDocumentVector(vectorId.trim());
                        if (chunkVector != null) {
                            double similarity = vectorUtils.calculateSimilarity(queryVector, chunkVector);
                            log.info("向量 {} 相似度: {}", vectorId, similarity);
                            chunkScores.add(new ChunkScore(doc, similarity, vectorId));
                        } else {
                            log.warn("向量 {} 在Redis中不存在", vectorId);
                        }
                    }
                } else {
                    log.warn("文档 {} 没有向量ID", doc.getTitle());
                }
            }

            chunkScores.sort((a, b) -> Double.compare(b.getScore(), a.getScore()));

            log.info("所有块相似度排序:");
            for (int i = 0; i < chunkScores.size(); i++) {
                log.info("  {}. {} - 相似度: {}", i + 1, chunkScores.get(i).getDocument().getTitle(),
                        chunkScores.get(i).getScore());
            }

            List<Document> result = new ArrayList<>();
            for (int i = 0; i < Math.min(topK, chunkScores.size()); i++) {
                Document doc = chunkScores.get(i).getDocument();
                if (!result.contains(doc)) {
                    result.add(doc);
                    log.info("添加文档到结果: {} (相似度: {})", doc.getTitle(), chunkScores.get(i).getScore());
                }
            }

            log.info("最终返回 {} 个相关文档", result.size());
            return result;
        } catch (Exception e) {
            log.error("搜索相关文档失败", e);
            e.printStackTrace();
            return new ArrayList<>();
        }
    }

    private static class ChunkScore {
        private Document document;
        private double score;
        private String vectorId;

        public ChunkScore(Document document, double score, String vectorId) {
            this.document = document;
            this.score = score;
            this.vectorId = vectorId;
        }

        public Document getDocument() {
            return document;
        }

        public double getScore() {
            return score;
        }

        public String getVectorId() {
            return vectorId;
        }
    }

    public Document getDocumentById(Long id) {
        return documentDao.selectById(id);
    }

    public List<Document> getDocumentsByUserId(Long userId) {
        QueryWrapper<Document> queryWrapper = new QueryWrapper<>();
        queryWrapper.eq("user_id", userId);
        return documentDao.selectList(queryWrapper);
    }

    public List<Document> getAllProcessedDocuments() {
        QueryWrapper<Document> queryWrapper = new QueryWrapper<>();
        queryWrapper.eq("status", 1);
        return documentDao.selectList(queryWrapper);
    }
}