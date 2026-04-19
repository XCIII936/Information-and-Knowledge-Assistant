package lms.ika.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import lms.ika.dao.DocumentMetadataDao;
import lms.ika.model.Document;
import lms.ika.model.DocumentMetadata;
import lms.ika.utils.VectorUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class RAGService {
    private static final Logger log = LoggerFactory.getLogger(RAGService.class);

    @Autowired
    private DocumentService documentService;
    @Autowired
    private DocumentMetadataDao documentMetadataDao;
    @Autowired
    private VectorUtils vectorUtils;
    @Autowired
    private RedisService redisService;
    @Autowired
    private QueryClassifier queryClassifier;
    @Autowired
    private LLMService llmService;

    public Map<String, Object> generateAnswerWithSource(String model, String query, String userId,
            LLMService llmService) {
        log.info("RAGService.generateAnswerWithSource 被调用, model: {}, query: {}, userId: {}", model, query, userId);
        try {
            List<Object> historyList = redisService.getChatHistory(userId, 10);
            List<String> chatHistory = new ArrayList<>();
            for (Object obj : historyList) {
                chatHistory.add(obj.toString());
            }
            log.info("获取到 {} 条聊天历史", chatHistory.size());

            QueryClassifier.QueryType queryType = queryClassifier.classifyQuery(query);
            log.info("问题类型: {}", queryType);

            String answer;
            List<Map<String, Object>> sources = new ArrayList<>();

            switch (queryType) {
                case STATISTICS:
                    log.info("使用统计类问题处理策略");
                    sources = getRelevantMetadataAsSources(query);
                    answer = handleStatisticsQuery(query, chatHistory, model, llmService);
                    break;
                case SEARCH:
                    log.info("使用查询类问题处理策略");
                    List<Document> documents = documentService.searchRelevantDocuments(query, 3);
                    log.info("检索到 {} 个文档", documents.size());

                    List<String> relevantDocs = documents.stream()
                            .map(doc -> "文档标题：" + doc.getTitle() + "\n" + doc.getContent())
                            .collect(Collectors.toList());

                    answer = llmService.generateResponseWithRAGAndHistory(model, query, relevantDocs, chatHistory);

                    for (Document doc : documents) {
                        Map<String, Object> source = new java.util.HashMap<>();
                        source.put("id", doc.getId());
                        source.put("title", doc.getTitle());
                        source.put("type", doc.getType());
                        sources.add(source);
                    }
                    break;
                case CHAT:
                default:
                    log.info("使用闲聊类问题处理策略");
                    answer = llmService.generateResponseWithRAGAndHistory(model, query, new ArrayList<>(), chatHistory);
                    break;
            }

            log.info("保存对话历史到Redis...");
            redisService.saveChatHistory(userId, query);
            redisService.saveChatHistory(userId, answer);

            Map<String, Object> result = new java.util.HashMap<>();
            result.put("answer", answer);
            result.put("sources", sources);
            result.put("queryType", queryType.toString());
            return result;
        } catch (Exception e) {
            log.error("生成回答失败", e);
            Map<String, Object> result = new java.util.HashMap<>();
            result.put("answer", "生成回答失败：" + e.getMessage());
            result.put("sources", new ArrayList<>());
            return result;
        }
    }

    private String handleStatisticsQuery(String query, List<String> chatHistory, String model, LLMService llmService) {
        try {
            QueryWrapper<DocumentMetadata> queryWrapper = new QueryWrapper<>();
            List<DocumentMetadata> allMetadata = documentMetadataDao.selectList(queryWrapper);
            log.info("获取到 {} 条文档元数据", allMetadata.size());

            List<DocumentMetadata> relevantMetadata = new ArrayList<>();
            String queryLower = query.toLowerCase();

            for (DocumentMetadata metadata : allMetadata) {
                boolean isRelevant = false;

                if (metadata.getTitle() != null && queryLower.contains(metadata.getTitle().toLowerCase())) {
                    isRelevant = true;
                }
                if (metadata.getSubject() != null && queryLower.contains(metadata.getSubject().toLowerCase())) {
                    isRelevant = true;
                }
                if (metadata.getDocType() != null && queryLower.contains(metadata.getDocType().toLowerCase())) {
                    isRelevant = true;
                }
                if (metadata.getKeywords() != null) {
                    String[] keywords = metadata.getKeywords().split(",");
                    for (String keyword : keywords) {
                        if (queryLower.contains(keyword.trim().toLowerCase())) {
                            isRelevant = true;
                            break;
                        }
                    }
                }

                if (isRelevant) {
                    relevantMetadata.add(metadata);
                }
            }

            if (relevantMetadata.isEmpty()) {
                relevantMetadata = allMetadata;
                log.info("未找到匹配的元数据，使用所有文档");
            } else {
                log.info("找到 {} 条相关元数据", relevantMetadata.size());
            }

            StringBuilder contextBuilder = new StringBuilder();
            contextBuilder.append("以下是相关文档的元数据信息：\n\n");

            for (DocumentMetadata metadata : relevantMetadata) {
                contextBuilder.append("文档标题: ").append(metadata.getTitle()).append("\n");
                contextBuilder.append("文档类型: ").append(metadata.getDocType()).append("\n");
                contextBuilder.append("主题: ").append(metadata.getSubject()).append("\n");
                contextBuilder.append("记录数量: ").append(metadata.getRecordCount()).append("\n");
                contextBuilder.append("关键词: ").append(metadata.getKeywords()).append("\n");
                contextBuilder.append("摘要: ").append(metadata.getSummary()).append("\n");
                contextBuilder.append("\n");
            }

            List<Long> relevantDocIds = relevantMetadata.stream()
                    .map(DocumentMetadata::getDocumentId)
                    .collect(Collectors.toList());

            List<Document> relevantDocuments = new ArrayList<>();
            for (Long docId : relevantDocIds) {
                Document doc = documentService.getDocumentById(docId);
                if (doc != null) {
                    relevantDocuments.add(doc);
                }
            }

            if (relevantDocuments.isEmpty()) {
                relevantDocuments = documentService.getAllProcessedDocuments();
                log.info("未找到相关文档，使用所有文档");
            } else {
                log.info("获取到 {} 个相关文档", relevantDocuments.size());
            }

            StringBuilder fullContentBuilder = new StringBuilder();
            fullContentBuilder.append(contextBuilder);
            fullContentBuilder.append("\n以下是相关文档的详细内容：\n\n");

            for (Document doc : relevantDocuments) {
                fullContentBuilder.append("=== 文档: ").append(doc.getTitle()).append(" ===\n");
                fullContentBuilder.append(doc.getContent()).append("\n\n");
            }

            List<String> relevantDocs = new ArrayList<>();
            relevantDocs.add(fullContentBuilder.toString());

            return llmService.generateResponseWithRAGAndHistory(model, query, relevantDocs, chatHistory);
        } catch (Exception e) {
            log.error("处理统计类问题失败", e);
            return "处理统计类问题失败：" + e.getMessage();
        }
    }

    private List<Map<String, Object>> getRelevantMetadataAsSources(String query) {
        List<Map<String, Object>> sources = new ArrayList<>();
        try {
            QueryWrapper<DocumentMetadata> queryWrapper = new QueryWrapper<>();
            List<DocumentMetadata> allMetadata = documentMetadataDao.selectList(queryWrapper);

            if (allMetadata.isEmpty()) {
                return sources;
            }

            StringBuilder metadataList = new StringBuilder();
            for (int i = 0; i < allMetadata.size(); i++) {
                DocumentMetadata m = allMetadata.get(i);
                metadataList.append(String.format("%d. 标题:%s, 类型:%s, 主题:%s, 关键词:%s, 摘要:%s\n",
                        i + 1,
                        m.getTitle(),
                        m.getDocType(),
                        m.getSubject(),
                        m.getKeywords(),
                        m.getSummary()));
            }

            String filterPrompt = String.format(
                    "请根据用户问题，从以下文档列表中选择最相关的文档ID（只返回数字列表，用逗号分隔，不要其他内容）：\n\n%s\n用户问题：%s",
                    metadataList.toString(), query);

            String filterResult = llmService.generateResponse("qwen3-max", filterPrompt, new ArrayList<>());
            log.info("文档过滤结果: {}", filterResult);

            filterResult = filterResult.replaceAll("[^0-9,]", "").trim();
            String[] selectedIds = filterResult.split(",");

            for (String idStr : selectedIds) {
                try {
                    int index = Integer.parseInt(idStr.trim()) - 1;
                    if (index >= 0 && index < allMetadata.size()) {
                        DocumentMetadata metadata = allMetadata.get(index);
                        Map<String, Object> source = new java.util.HashMap<>();
                        source.put("id", metadata.getDocumentId());
                        source.put("title", metadata.getTitle());
                        source.put("docType", metadata.getDocType());
                        source.put("subject", metadata.getSubject());
                        source.put("recordCount", metadata.getRecordCount());
                        sources.add(source);
                    }
                } catch (NumberFormatException e) {
                    log.warn("解析文档ID失败: {}", idStr);
                }
            }

            if (sources.isEmpty()) {
                for (DocumentMetadata metadata : allMetadata) {
                    Map<String, Object> source = new java.util.HashMap<>();
                    source.put("id", metadata.getDocumentId());
                    source.put("title", metadata.getTitle());
                    source.put("docType", metadata.getDocType());
                    source.put("subject", metadata.getSubject());
                    source.put("recordCount", metadata.getRecordCount());
                    sources.add(source);
                }
            }
        } catch (Exception e) {
            log.error("获取元数据失败", e);
        }
        return sources;
    }
}
