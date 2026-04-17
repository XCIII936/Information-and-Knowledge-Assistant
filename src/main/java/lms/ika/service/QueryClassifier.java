package lms.ika.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
public class QueryClassifier {
    private static final Logger log = LoggerFactory.getLogger(QueryClassifier.class);

    @Autowired
    private LLMService llmService;

    public enum QueryType {
        STATISTICS,
        SEARCH,
        CHAT
    }

    public QueryType classifyQuery(String query) {
        try {
            String prompt = String.format(
                "请判断以下用户问题属于哪种类型，只返回一个JSON对象，不要包含其他内容：\n" +
                "{\n" +
                "  \"type\": \"statistics\" 或 \"search\" 或 \"chat\"\n" +
                "}\n\n" +
                "类型说明：\n" +
                "- statistics: 需要获取全部文档才能回答的问题。包括：\n" +
                "  * 统计类：\"有几个班级\"、\"多少人\"、\"多少章\"、\"男女比例\"\n" +
                "  * 特定实体的详细查询：\"三年二班男生中学号最大的是谁\"、\"三年一班的女生有哪些\"\n" +
                "  * 列举类：\"列出所有班级\"、\"所有学生信息\"\n" +
                "  * 任何涉及特定班级/文档的完整数据查询\n" +
                "- search: 需要检索文档内容片段回答的问题，如\"TCP握手是什么\"、\"HTTP和HTTPS区别\"、\"陈二是哪个班的\"\n" +
                "- chat: 闲聊类问题，如\"你好\"、\"谢谢\"、\"你是谁\"等不需要检索的问题\n\n" +
                "用户问题：%s",
                query
            );

            String result = llmService.generateResponseWithRAG("qwen3-max", prompt, new ArrayList<>());
            log.info("问题分类结果: {}", result);

            result = result.replaceAll("```json\\s*", "").replaceAll("```\\s*", "").trim();
            ObjectMapper mapper = new ObjectMapper();
            JsonNode node = mapper.readTree(result);

            String type = node.get("type").asText().toLowerCase();
            switch (type) {
                case "statistics":
                    return QueryType.STATISTICS;
                case "search":
                    return QueryType.SEARCH;
                case "chat":
                default:
                    return QueryType.CHAT;
            }
        } catch (Exception e) {
            log.error("问题分类失败，使用默认策略", e);
            return QueryType.SEARCH;
        }
    }
}
