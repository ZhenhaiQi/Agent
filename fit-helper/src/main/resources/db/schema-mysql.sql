-- AI 会话记忆表（MySQL 8+）
-- 一条记录 = 一条 ChatMessage，message_json 由 langchain4j ChatMessageSerializer 生成。
CREATE TABLE IF NOT EXISTS ai_chat_message
(
    id           BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键，同时决定消息顺序',
    memory_id    VARCHAR(64)  NOT NULL COMMENT '会话 ID（@MemoryId）',
    message_json MEDIUMTEXT   NOT NULL COMMENT 'ChatMessage 序列化 JSON',
    created_at   DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '写入时间',
    PRIMARY KEY (id),
    KEY idx_memory_id_id (memory_id, id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT ='AI 会话记忆';
