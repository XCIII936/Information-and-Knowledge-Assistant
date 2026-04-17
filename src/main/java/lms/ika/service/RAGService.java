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
                    answer = handleStatisticsQuery(query, chatHistory, model, llmService);
                    sources = getAllMetadataAsSources();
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

            StringBuilder contextBuilder = new StringBuilder();
            contextBuilder.append("以下是所有文档的元数据信息：\n\n");

            for (DocumentMetadata metadata : allMetadata) {
                contextBuilder.append("文档标题: ").append(metadata.getTitle()).append("\n");
                contextBuilder.append("文档类型: ").append(metadata.getDocType()).append("\n");
                contextBuilder.append("主题: ").append(metadata.getSubject()).append("\n");
                contextBuilder.append("记录数量: ").append(metadata.getRecordCount()).append("\n");
                contextBuilder.append("关键词: ").append(metadata.getKeywords()).append("\n");
                contextBuilder.append("摘要: ").append(metadata.getSummary()).append("\n");
                contextBuilder.append("\n");
            }

            List<Document> allDocuments = documentService.getAllProcessedDocuments();
            log.info("获取到 {} 个已处理文档", allDocuments.size());

            StringBuilder fullContentBuilder = new StringBuilder();
            fullContentBuilder.append(contextBuilder);
            fullContentBuilder.append("\n以下是所有文档的详细内容：\n\n");

            for (Document doc : allDocuments) {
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

    private List<Map<String, Object>> getAllMetadataAsSources() {
        List<Map<String, Object>> sources = new ArrayList<>();
        try {
            QueryWrapper<DocumentMetadata> queryWrapper = new QueryWrapper<>();
            List<DocumentMetadata> allMetadata = documentMetadataDao.selectList(queryWrapper);

            for (DocumentMetadata metadata : allMetadata) {
                Map<String, Object> source = new java.util.HashMap<>();
                source.put("id", metadata.getDocumentId());
                source.put("title", metadata.getTitle());
                source.put("docType", metadata.getDocType());
                source.put("subject", metadata.getSubject());
                source.put("recordCount", metadata.getRecordCount());
                sources.add(source);
            }
        } catch (Exception e) {
            log.error("获取元数据失败", e);
        }
        return sources;
    }
}
