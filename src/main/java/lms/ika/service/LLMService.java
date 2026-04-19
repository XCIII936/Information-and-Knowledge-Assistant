package lms.ika.service;

import com.alibaba.cloud.ai.dashscope.chat.DashScopeChatOptions;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import lms.ika.tools.MathTools;
import lms.ika.tools.TimeTools;

import java.util.ArrayList;
import java.util.List;

@Service
public class LLMService {
    private static final Logger log = LoggerFactory.getLogger(LLMService.class);

    @Value("${dashscope.models.qwen3-max}")
    private String qwen3MaxModel;

    @Value("${dashscope.models.deepseek-v32}")
    private String deepseekV32Model;

    @Autowired
    private ChatModel chatModel;

    @Autowired
    private TimeTools timeTools;

    @Autowired
    private MathTools mathTools;

    public String generateResponse(String model, String prompt, List<String> context) {
        ChatClient chatClient = ChatClient.builder(chatModel).build();

        List<Message> messages = new ArrayList<>();

        if (context != null && !context.isEmpty()) {
            for (String msg : context) {
                messages.add(new UserMessage(msg));
            }
        }

        messages.add(new UserMessage(prompt));

        try {
            return chatClient.prompt()
                    .options(DashScopeChatOptions.builder()
                            .withModel(model)
                            .withTemperature(0.7)
                            .withMaxToken(2000)
                            .build())
                    .messages(messages)
                    .call()
                    .content();
        } catch (Exception e) {
            return "调用大模型API异常: " + e.getMessage();
        }
    }

    public String generateResponseWithRAGAndHistory(String model, String prompt, List<String> relevantDocs,
            List<String> chatHistory) {
        ChatClient chatClient = ChatClient.builder(chatModel).build();

        StringBuilder contextBuilder = new StringBuilder();
        contextBuilder.append("请根据以下参考文档回答问题。如果参考文档中没有相关信息，请明确说明。\n\n");
        contextBuilder.append("参考文档：\n");

        if (relevantDocs != null && !relevantDocs.isEmpty()) {
            for (int i = 0; i < relevantDocs.size(); i++) {
                contextBuilder.append("文档").append(i + 1).append(": ").append(relevantDocs.get(i)).append("\n\n");
            }
        } else {
            contextBuilder.append("暂无参考文档\n\n");
        }

        List<Message> messages = new ArrayList<>();
        messages.add(new SystemMessage(contextBuilder.toString()));

        if (chatHistory != null && !chatHistory.isEmpty()) {
            for (int i = 0; i < chatHistory.size(); i++) {
                if (i % 2 == 0) {
                    messages.add(new UserMessage(chatHistory.get(i)));
                } else {
                    messages.add(new AssistantMessage(chatHistory.get(i)));
                }
            }
        }

        messages.add(new UserMessage(prompt));

        try {
            return chatClient.prompt()
                    .options(DashScopeChatOptions.builder()
                            .withModel(model)
                            .withTemperature(0.7)
                            .withMaxToken(2000)
                            .build())
                    .messages(messages)
                    .tools(timeTools, mathTools)
                    .call()
                    .content();
        } catch (Exception e) {
            return "调用大模型API异常: " + e.getMessage();
        }
    }

    public String generateResponseWithRAG(String model, String prompt, List<String> relevantDocs) {
        return generateResponseWithRAGAndHistory(model, prompt, relevantDocs, null);
    }

    public String getQwen3MaxResponse(String prompt, List<String> context) {
        return generateResponse(qwen3MaxModel, prompt, context);
    }

    public String getDeepseekV32Response(String prompt, List<String> context) {
        return generateResponse(deepseekV32Model, prompt, context);
    }

    public String getQwen3MaxResponseWithRAG(String prompt, List<String> relevantDocs) {
        return generateResponseWithRAG(qwen3MaxModel, prompt, relevantDocs);
    }

    public String getDeepseekV32ResponseWithRAG(String prompt, List<String> relevantDocs) {
        return generateResponseWithRAG(deepseekV32Model, prompt, relevantDocs);
    }
}
