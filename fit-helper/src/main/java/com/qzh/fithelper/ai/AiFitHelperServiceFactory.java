package com.qzh.fithelper.ai;

import dev.langchain4j.memory.chat.ChatMemoryProvider;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.rag.content.retriever.ContentRetriever;
import dev.langchain4j.service.AiServices;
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
    private ChatMemoryProvider chatMemoryProvider;

    @Resource
    private ContentRetriever contentRetriever;

    @Bean
    public AiFitHelperService aiFitHelperService() {
        return AiServices.builder(AiFitHelperService.class)
                .chatModel(chatModel)
                .chatMemoryProvider(chatMemoryProvider)
                // 回答前先从 doc/ 知识库里检索相关片段拼进上下文
                .contentRetriever(contentRetriever)
                .build();
    }
}
