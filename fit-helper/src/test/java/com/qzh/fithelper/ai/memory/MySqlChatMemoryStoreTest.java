package com.qzh.fithelper.ai.memory;

import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.ChatMessageDeserializer;
import dev.langchain4j.data.message.ChatMessageSerializer;
import dev.langchain4j.data.message.ImageContent;
import dev.langchain4j.data.message.SystemMessage;
import dev.langchain4j.data.message.TextContent;
import dev.langchain4j.data.message.UserMessage;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 纯单元测试：验证 MySQL 存储的序列化、顺序与覆盖语义，不需要真实数据库。
 *
 * @author qizhenhai
 */
class MySqlChatMemoryStoreTest {

    private final AiChatMessageRepository repository = mock(AiChatMessageRepository.class);

    private final MySqlChatMemoryStore store = new MySqlChatMemoryStore(repository);

    @Test
    void getMessages_shouldDeserializeInStoredOrder() {
        when(repository.findByMemoryIdOrderByIdAsc("s1")).thenReturn(List.of(
                new AiChatMessage("s1", ChatMessageSerializer.messageToJson(SystemMessage.from("sys"))),
                new AiChatMessage("s1", ChatMessageSerializer.messageToJson(UserMessage.from("hi"))),
                new AiChatMessage("s1", ChatMessageSerializer.messageToJson(AiMessage.from("hello")))
        ));

        List<ChatMessage> messages = store.getMessages("s1");

        assertThat(messages).hasSize(3);
        assertThat(messages).containsExactly(
                SystemMessage.from("sys"),
                UserMessage.from("hi"),
                AiMessage.from("hello")
        );
    }

    @Test
    void getMessages_shouldReturnEmptyListWhenNoHistory() {
        when(repository.findByMemoryIdOrderByIdAsc("empty")).thenReturn(List.of());

        assertThat(store.getMessages("empty")).isEmpty();
    }

    @Test
    @SuppressWarnings("unchecked")
    void updateMessages_shouldReplaceWholeSession() {
        ChatMessage sys = SystemMessage.from("sys");
        ChatMessage user = UserMessage.from("我想增肌");

        store.updateMessages("s1", List.of(sys, user));

        verify(repository).deleteByMemoryId("s1");
        verify(repository).flush();

        ArgumentCaptor<List<AiChatMessage>> captor = ArgumentCaptor.forClass(List.class);
        verify(repository).saveAll(captor.capture());
        List<AiChatMessage> saved = captor.getValue();

        assertThat(saved).hasSize(2);
        assertThat(saved).allSatisfy(row -> assertThat(row.getMemoryId()).isEqualTo("s1"));
        assertThat(dev.langchain4j.data.message.ChatMessageDeserializer.messageFromJson(saved.get(1).getMessageJson()))
                .isEqualTo(user);
    }

    @Test
    void deleteMessages_shouldDeleteByMemoryId() {
        store.deleteMessages("s1");

        verify(repository).deleteByMemoryId("s1");
        verify(repository, never()).saveAll(anyList());
    }

    @Test
    @SuppressWarnings("unchecked")
    void updateMessages_shouldNotStoreBase64Image() {
        String base64 = "A".repeat(4096);
        ChatMessage user = UserMessage.from(
                TextContent.from("这顿饭多少热量"),
                ImageContent.from(base64, "image/png"));

        store.updateMessages("s1", List.of(user));

        ArgumentCaptor<List<AiChatMessage>> captor = ArgumentCaptor.forClass(List.class);
        verify(repository).saveAll(captor.capture());
        String json = captor.getValue().getFirst().getMessageJson();

        assertThat(json).doesNotContain(base64);
        assertThat(json).contains("[图片]");
        ChatMessage stored = ChatMessageDeserializer.messageFromJson(json);
        assertThat(stored).isEqualTo(UserMessage.from(
                TextContent.from("这顿饭多少热量"),
                TextContent.from("[图片]")));
    }

    @Test
    @SuppressWarnings("unchecked")
    void updateMessages_shouldKeepImageUrl() {
        ChatMessage user = UserMessage.from(
                ImageContent.from("https://example.com/meal.jpg"));

        store.updateMessages("s1", List.of(user));

        ArgumentCaptor<List<AiChatMessage>> captor = ArgumentCaptor.forClass(List.class);
        verify(repository).saveAll(captor.capture());
        ChatMessage stored = ChatMessageDeserializer.messageFromJson(
                captor.getValue().getFirst().getMessageJson());

        assertThat(stored).isEqualTo(UserMessage.from(ImageContent.from("https://example.com/meal.jpg")));
    }
}
