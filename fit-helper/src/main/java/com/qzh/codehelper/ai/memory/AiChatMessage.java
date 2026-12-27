package com.qzh.codehelper.ai.memory;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * 会话记忆中的单条消息，一条记录对应一条 {@link dev.langchain4j.data.message.ChatMessage}。
 * <p>
 * 消息本身用 langchain4j 的 {@code ChatMessageSerializer} 序列化成 JSON 落库，
 * 避免为 SystemMessage / UserMessage / AiMessage / ToolExecutionResultMessage 逐个建模。
 *
 * @author qizhenhai
 */
@Entity
@Table(name = "ai_chat_message")
@Getter
@Setter
@NoArgsConstructor
public class AiChatMessage {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /**
     * 会话 ID，即 AiService 方法上 {@code @MemoryId} 传入的值。
     */
    @Column(name = "memory_id", nullable = false, length = 64)
    private String memoryId;

    @Column(name = "message_json", nullable = false, columnDefinition = "MEDIUMTEXT")
    private String messageJson;

    /**
     * 由数据库默认值填充，应用侧只读。
     */
    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private LocalDateTime createdAt;

    public AiChatMessage(String memoryId, String messageJson) {
        this.memoryId = memoryId;
        this.messageJson = messageJson;
    }
}
