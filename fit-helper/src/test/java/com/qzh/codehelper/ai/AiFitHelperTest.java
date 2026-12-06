package com.qzh.codehelper.ai;

import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.SystemMessage;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.chat.response.ChatResponse;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 纯单元测试：不启动 Spring，不打真实网络，不需要 API Key。
 *
 * @author qizhenhai
 */
@SpringBootTest
class AiFitHelperTest {
    @Resource
    private AiFitHelper aiFitHelper;

    private static AiFitHelper newHelper(ChatModel chatModel) {
        AiFitHelper aiFitHelper = new AiFitHelper();
        ReflectionTestUtils.setField(aiFitHelper, "chatModel", chatModel);
        return aiFitHelper;
    }

    @Test
    void chat_shouldReturnAiMessageText() {
        ChatModel chatModel = mock(ChatModel.class);
        when(chatModel.chat(anyList()))
                .thenReturn(ChatResponse.builder().aiMessage(AiMessage.from("你好，我是 AI")).build());

        String reply = newHelper(chatModel).chat("你好，我是agent开发初学者");

        assertThat(reply).isEqualTo("你好，我是 AI");
    }

    @Test
    @SuppressWarnings("unchecked")
    void chat_shouldSendSystemMessageFirst() {
        ChatModel chatModel = mock(ChatModel.class);
        when(chatModel.chat(anyList()))
                .thenReturn(ChatResponse.builder().aiMessage(AiMessage.from("ok")).build());

        newHelper(chatModel).chat("我想减脂");

        ArgumentCaptor<List<ChatMessage>> captor = ArgumentCaptor.forClass(List.class);
        verify(chatModel).chat(captor.capture());
        List<ChatMessage> sent = captor.getValue();

        assertThat(sent).hasSize(2);
        assertThat(sent.get(0)).isInstanceOf(SystemMessage.class);
        assertThat(((SystemMessage) sent.get(0)).text()).contains("健身与营养教练");
        assertThat(sent.get(1)).isInstanceOf(UserMessage.class);
        assertThat(((UserMessage) sent.get(1)).singleText()).isEqualTo("我想减脂");
    }

    @Test
    void chat() {
        aiFitHelper.chat("你好，我正在进行碳循环减脂");
    }
}
