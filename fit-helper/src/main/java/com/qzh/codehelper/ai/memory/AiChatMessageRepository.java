package com.qzh.codehelper.ai.memory;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/**
 * @author qizhenhai
 */
public interface AiChatMessageRepository extends JpaRepository<AiChatMessage, Long> {

    /**
     * 自增主键天然保持写入顺序，等价于消息在会话中的先后顺序。
     */
    List<AiChatMessage> findByMemoryIdOrderByIdAsc(String memoryId);

    void deleteByMemoryId(String memoryId);
}
