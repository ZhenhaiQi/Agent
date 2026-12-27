package com.qzh.codehelper.ai;

import dev.langchain4j.memory.chat.ChatMemoryProvider;
import dev.langchain4j.memory.chat.MessageWindowChatMemory;
import dev.langchain4j.store.memory.chat.ChatMemoryStore;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 会话记忆装配：每个 sessionId 一个滑动窗口，窗口外的消息由 {@link ChatMemoryStore} 持久化。
 *
 * @author qizhenhai
 */
@Configuration
public class AiChatMemoryConfig {

    /**
     * 窗口内保留的消息条数（含 SystemMessage），防止上下文无限增长。
     */
    private static final int MAX_MESSAGES = 20;

    @Bean
    public ChatMemoryProvider chatMemoryProvider(ChatMemoryStore chatMemoryStore) {
        return memoryId -> MessageWindowChatMemory.builder()
                .id(memoryId)
                .maxMessages(MAX_MESSAGES)
                .chatMemoryStore(chatMemoryStore)
                .build();
    }
}
