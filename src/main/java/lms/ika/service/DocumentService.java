package lms.ika.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import lms.ika.dao.DocumentDao;
import lms.ika.dao.DocumentMetadataDao;
import lms.ika.model.Document;
import lms.ika.model.DocumentMetadata;
import lms.ika.utils.BM25;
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
import java.util.Set;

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
    private static final int RRF_K = 60;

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
            log.info("开始BM25+RRF混合检索，查询: {}", query);

            QueryWrapper<Document> queryWrapper = new QueryWrapper<>();
            queryWrapper.eq("status", 1);
            List<Document> documents = documentDao.selectList(queryWrapper);

            log.info("找到 {} 个已处理的文档", documents.size());

            if (documents.isEmpty()) {
                log.warn("没有找到已处理的文档，请确认文档上传并处理成功");
                return new ArrayList<>();
            }

            QueryWrapper<DocumentMetadata> metadataQuery = new QueryWrapper<>();
            List<DocumentMetadata> allMetadata = documentMetadataDao.selectList(metadataQuery);
            Map<Long, DocumentMetadata> metadataMap = new java.util.HashMap<>();
            for (DocumentMetadata m : allMetadata) {
                metadataMap.put(m.getDocumentId(), m);
            }

            List<String> bm25Texts = new ArrayList<>();
            for (Document doc : documents) {
                DocumentMetadata meta = metadataMap.get(doc.getId());
                StringBuilder text = new StringBuilder();
                text.append(doc.getTitle()).append(" ");
                if (meta != null) {
                    if (meta.getSubject() != null)
                        text.append(meta.getSubject()).append(" ");
                    if (meta.getKeywords() != null)
                        text.append(meta.getKeywords()).append(" ");
                    if (meta.getSummary() != null)
                        text.append(meta.getSummary()).append(" ");
                }
                if (doc.getContent() != null) {
                    text.append(doc.getContent().substring(0, Math.min(1000, doc.getContent().length())));
                }
                bm25Texts.add(text.toString());
            }

            BM25 bm25 = new BM25();
            bm25.indexDocuments(bm25Texts);

            double[] queryVector = vectorUtils.generateEmbedding(query);
            log.info("查询向量生成成功，维度: {}", queryVector.length);

            Map<Long, Integer> vectorRankMap = new java.util.HashMap<>();
            Map<Long, Double> vectorScoreMap = new java.util.HashMap<>();
            List<VectorRankEntry> vectorEntries = new ArrayList<>();

            for (int i = 0; i < documents.size(); i++) {
                Document doc = documents.get(i);
                double maxSimilarity = 0.0;
                if (doc.getVectorId() != null && !doc.getVectorId().isEmpty()) {
                    String[] vectorIds = doc.getVectorId().split(",");
                    for (String vectorId : vectorIds) {
                        double[] chunkVector = redisService.getDocumentVector(vectorId.trim());
                        if (chunkVector != null) {
                            double similarity = vectorUtils.calculateSimilarity(queryVector, chunkVector);
                            if (similarity > maxSimilarity) {
                                maxSimilarity = similarity;
                            }
                        }
                    }
                }
                if (maxSimilarity > 0) {
                    vectorEntries.add(new VectorRankEntry(doc.getId(), maxSimilarity));
                    vectorScoreMap.put(doc.getId(), maxSimilarity);
                }
            }

            vectorEntries.sort((a, b) -> Double.compare(b.getSimilarity(), a.getSimilarity()));
            for (int i = 0; i < vectorEntries.size(); i++) {
                vectorRankMap.put(vectorEntries.get(i).getDocId(), i + 1);
            }

            Map<Long, Integer> bm25RankMap = new java.util.HashMap<>();
            List<BM25RankEntry> bm25Entries = new ArrayList<>();

            for (int i = 0; i < documents.size(); i++) {
                double score = bm25.score(i, query);
                if (score > 0) {
                    bm25Entries.add(new BM25RankEntry(documents.get(i).getId(), score));
                }
            }

            bm25Entries.sort((a, b) -> Double.compare(b.getBm25Score(), a.getBm25Score()));
            for (int i = 0; i < bm25Entries.size(); i++) {
                bm25RankMap.put(bm25Entries.get(i).getDocId(), i + 1);
            }

            Map<Long, Double> rrfScores = new java.util.HashMap<>();
            Set<Long> allDocIds = new java.util.HashSet<>();
            allDocIds.addAll(vectorRankMap.keySet());
            allDocIds.addAll(bm25RankMap.keySet());

            for (Long docId : allDocIds) {
                double rrfScore = 0.0;
                if (vectorRankMap.containsKey(docId)) {
                    rrfScore += 1.0 / (RRF_K + vectorRankMap.get(docId));
                }
                if (bm25RankMap.containsKey(docId)) {
                    rrfScore += 1.0 / (RRF_K + bm25RankMap.get(docId));
                }
                rrfScores.put(docId, rrfScore);
            }

            List<RRFEntry> rrfEntries = new ArrayList<>();
            for (Map.Entry<Long, Double> entry : rrfScores.entrySet()) {
                rrfEntries.add(new RRFEntry(entry.getKey(), entry.getValue()));
            }
            rrfEntries.sort((a, b) -> Double.compare(b.getRrfScore(), a.getRrfScore()));

            log.info("RRF融合结果排序:");
            for (int i = 0; i < Math.min(10, rrfEntries.size()); i++) {
                RRFEntry e = rrfEntries.get(i);
                Document doc = documents.stream().filter(d -> d.getId().equals(e.getDocId())).findFirst().orElse(null);
                if (doc != null) {
                    Integer vRank = vectorRankMap.get(e.getDocId());
                    Integer bRank = bm25RankMap.get(e.getDocId());
                    Double vScore = vectorScoreMap.get(e.getDocId());
                    log.info("  {}. {} - RRF: {}, 向量排名: {}, BM25排名: {}, 向量相似度: {}",
                            i + 1, doc.getTitle(), e.getRrfScore(),
                            vRank != null ? vRank : "N/A",
                            bRank != null ? bRank : "N/A",
                            vScore != null ? vScore : 0.0);
                }
            }

            List<Document> result = new ArrayList<>();
            for (int i = 0; i < Math.min(topK, rrfEntries.size()); i++) {
                Long docId = rrfEntries.get(i).getDocId();
                documents.stream().filter(d -> d.getId().equals(docId)).findFirst().ifPresent(result::add);
            }

            log.info("最终返回 {} 个相关文档", result.size());
            return result;
        } catch (Exception e) {
            log.error("搜索相关文档失败", e);
            e.printStackTrace();
            return new ArrayList<>();
        }
    }

    private static class VectorRankEntry {
        private Long docId;
        private double similarity;

        public VectorRankEntry(Long docId, double similarity) {
            this.docId = docId;
            this.similarity = similarity;
        }

        public Long getDocId() {
            return docId;
        }

        public double getSimilarity() {
            return similarity;
        }
    }

    private static class BM25RankEntry {
        private Long docId;
        private double bm25Score;

        public BM25RankEntry(Long docId, double bm25Score) {
            this.docId = docId;
            this.bm25Score = bm25Score;
        }

        public Long getDocId() {
            return docId;
        }

        public double getBm25Score() {
            return bm25Score;
        }
    }

    private static class RRFEntry {
        private Long docId;
        private double rrfScore;

        public RRFEntry(Long docId, double rrfScore) {
            this.docId = docId;
            this.rrfScore = rrfScore;
        }

        public Long getDocId() {
            return docId;
        }

        public double getRrfScore() {
            return rrfScore;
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