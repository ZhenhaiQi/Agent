package com.qzh.fithelper.ai.memory;

import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.ChatMessageDeserializer;
import dev.langchain4j.data.message.ChatMessageSerializer;
import dev.langchain4j.data.message.Content;
import dev.langchain4j.data.message.ImageContent;
import dev.langchain4j.data.message.TextContent;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.store.memory.chat.ChatMemoryStore;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;

/**
 * 基于 MySQL 的会话记忆存储。
 * <p>
 * langchain4j 的 {@code MessageWindowChatMemory} 每次都会把「窗口内的完整消息列表」交给
 * {@link #updateMessages}，所以这里的实现语义是「整段覆盖」：先删掉该会话的旧记录，再按顺序写入新列表。
 * <p>
 * 图片只落图片地址（URL），base64 一律不写库：{@code UserMessage} 里的 {@code ImageContent}
 * 如果是 URL 就原样保留，如果是 base64 就替换成占位文本，避免几 MB 的 base64 撑爆 TEXT 列和上下文。
 *
 * @author qizhenhai
 */
@Component
@RequiredArgsConstructor
public class MySqlChatMemoryStore implements ChatMemoryStore {

    /**
     * base64 图片落库时的占位文本。
     */
    private static final String BASE64_IMAGE_PLACEHOLDER = "[图片]";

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
                .map(MySqlChatMemoryStore::forStorage)
                .map(message -> new AiChatMessage(id, ChatMessageSerializer.messageToJson(message)))
                .toList());
    }

    @Override
    @Transactional
    public void deleteMessages(Object memoryId) {
        repository.deleteByMemoryId(toMemoryId(memoryId));
    }

    /**
     * 落库前把 base64 图片替换成占位文本，只保留图片 URL。
     */
    private static ChatMessage forStorage(ChatMessage message) {
        if (!(message instanceof UserMessage userMessage)) {
            return message;
        }
        List<Content> contents = userMessage.contents();
        if (contents.stream().noneMatch(ImageContent.class::isInstance)) {
            return message;
        }

        List<Content> stored = new ArrayList<>(contents.size());
        for (Content content : contents) {
            if (content instanceof ImageContent imageContent) {
                if (imageContent.image().url() != null) {
                    stored.add(new ImageContent(imageContent.image().url()));
                } else {
                    stored.add(TextContent.from(BASE64_IMAGE_PLACEHOLDER));
                }
            } else {
                stored.add(content);
            }
        }
        return UserMessage.from(stored);
    }

    private static String toMemoryId(Object memoryId) {
        if (memoryId == null) {
            throw new IllegalArgumentException("memoryId must not be null");
        }
        return memoryId.toString();
    }
}
