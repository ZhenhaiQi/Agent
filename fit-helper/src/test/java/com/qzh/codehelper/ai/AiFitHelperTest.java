package com.qzh.codehelper.ai;

import dev.langchain4j.data.message.ImageContent;
import dev.langchain4j.data.message.TextContent;
import dev.langchain4j.data.message.UserMessage;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 纯单元测试：不启动 Spring，不打真实网络，不需要 MySQL 与 API Key。
 *
 * @author qizhenhai
 */
class AiFitHelperTest {

    private final AiFitHelperService service = mock(AiFitHelperService.class);

    private AiFitHelper newHelper() {
        AiFitHelper aiFitHelper = new AiFitHelper();
        ReflectionTestUtils.setField(aiFitHelper, "aiFitHelperService", service);
        return aiFitHelper;
    }

    @Test
    void chat_shouldPassSessionIdAndMessageThrough() {
        when(service.chat("s1", "你好")).thenReturn("你好，我是 AI");

        assertThat(newHelper().chat("s1", "你好")).isEqualTo("你好，我是 AI");
        verify(service).chat("s1", "你好");
    }

    @Test
    void chat_shouldForwardMultimodalContents() {
        UserMessage userMessage = UserMessage.from(
                TextContent.from("这张体态图有什么问题"),
                ImageContent.from("https://example.com/a.png")
        );
        when(service.chat("s1", userMessage.contents())).thenReturn("圆肩");

        assertThat(newHelper().chat("s1", userMessage)).isEqualTo("圆肩");
        verify(service).chat("s1", userMessage.contents());
    }
}
