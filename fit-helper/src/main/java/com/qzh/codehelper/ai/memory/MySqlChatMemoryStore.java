package com.qzh.codehelper.ai.memory;

import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.ChatMessageDeserializer;
import dev.langchain4j.data.message.ChatMessageSerializer;
import dev.langchain4j.store.memory.chat.ChatMemoryStore;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * 基于 MySQL 的会话记忆存储。
 * <p>
 * langchain4j 的 {@code MessageWindowChatMemory} 每次都会把「窗口内的完整消息列表」交给
 * {@link #updateMessages}，所以这里的实现语义是「整段覆盖」：先删掉该会话的旧记录，再按顺序写入新列表。
 *
 * @author qizhenhai
 */
@Component
@RequiredArgsConstructor
public class MySqlChatMemoryStore implements ChatMemoryStore {

    private final AiChatMessageRepository repository;

    @Override
    public List<ChatMessage> getMessages(Object memoryId) {
        return repository.findByMemoryIdOrderByIdAsc(toMemoryId(memoryId)).stream()
                .map(row -> ChatMessageDeserializer.messageFromJson(row.getMessageJson()))
                .toList();
    }

    @Override
    @Transactional
    public void updateMessages(Object memoryId, List<ChatMessage> messages) {
        String id = toMemoryId(memoryId);
        repository.deleteByMemoryId(id);
        // 先落库删除，避免批量插入与删除在 flush 时顺序不可控
        repository.flush();
        repository.saveAll(messages.stream()
                .map(message -> new AiChatMessage(id, ChatMessageSerializer.messageToJson(message)))
                .toList());
    }

    @Override
    @Transactional
    public void deleteMessages(Object memoryId) {
        repository.deleteByMemoryId(toMemoryId(memoryId));
    }

    private static String toMemoryId(Object memoryId) {
        if (memoryId == null) {
            throw new IllegalArgumentException("memoryId must not be null");
        }
        return memoryId.toString();
    }
}
