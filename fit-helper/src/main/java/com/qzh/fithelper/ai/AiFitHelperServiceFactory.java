package com.qzh.fithelper.ai;

import com.qzh.fithelper.ai.guardrail.SensitiveWordInputGuardrail;
import com.qzh.fithelper.ai.guardrail.SensitiveWordOutputGuardrail;
import dev.langchain4j.memory.chat.ChatMemoryProvider;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.chat.StreamingChatModel;
import dev.langchain4j.rag.RetrievalAugmentor;
import dev.langchain4j.service.AiServices;
import dev.langchain4j.service.tool.ToolProvider;
import jakarta.annotation.Resource;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 手工装配 AI Service，避免依赖 {@code @AiService} 注解的自动扫描。
 * <p>
 * 记忆由 {@link ChatMemoryProvider}（内部走 MySQL）提供，方法上的 {@code @MemoryId} 按会话隔离上下文。
 *
 * @author qizhenhai
 */
@Configuration
public class AiFitHelperServiceFactory {

    @Resource(name = "openAiChatModel")
    private ChatModel chatModel;

    @Resource
    private StreamingChatModel streamingChatModel;

    @Resource
    private ChatMemoryProvider chatMemoryProvider;

    @Resource
    private RetrievalAugmentor retrievalAugmentor;

    @Resource
    private ToolProvider toolProvider;

    @Resource
    private SensitiveWordInputGuardrail sensitiveWordInputGuardrail;

    @Resource
    private SensitiveWordOutputGuardrail sensitiveWordOutputGuardrail;

    @Bean
    public AiFitHelperService aiFitHelperService() {
        return AiServices.builder(AiFitHelperService.class)
                .chatModel(chatModel)
                // chatStream(TokenStream) 这个方法走流式模型
                .streamingChatModel(streamingChatModel)
                .chatMemoryProvider(chatMemoryProvider)
                // 回答前先从 doc/ 知识库里检索相关片段拼进上下文
                // （用 retrievalAugmentor 而不是 contentRetriever，是为了兼容带图片的多模态消息）
                .retrievalAugmentor(retrievalAugmentor)
                // 不把检索到的片段和格式指令写进会话记忆，只存用户原话（图片由 MySqlChatMemoryStore 降级成 URL/占位符）
                .storeRetrievedContentInChatMemory(false)
                // 敏感词护栏：输入/输出各拦一道
                .inputGuardrails(sensitiveWordInputGuardrail)
                .outputGuardrails(sensitiveWordOutputGuardrail)
                .build();
    }

    /**
     * 带工具（Open Food Facts 包装食品查询 + PubMed 文献检索）的 AI Service，和上面的结构化输出方法分开，
     * 避免工具定义影响 {@code chatForReport} / {@code analyzeFoodPhoto} 的 JSON 输出约束。
     */
    @Bean
    public AiFitHelperToolService aiFitHelperToolService() {
        return AiServices.builder(AiFitHelperToolService.class)
                .chatModel(chatModel)
                .streamingChatModel(streamingChatModel)
                .chatMemoryProvider(chatMemoryProvider)
                .retrievalAugmentor(retrievalAugmentor)
                .storeRetrievedContentInChatMemory(false)
                .toolProvider(toolProvider)
                .inputGuardrails(sensitiveWordInputGuardrail)
                .outputGuardrails(sensitiveWordOutputGuardrail)
                .build();
    }
}
