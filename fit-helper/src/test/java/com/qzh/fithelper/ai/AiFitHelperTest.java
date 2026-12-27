package com.qzh.fithelper.ai;

import dev.langchain4j.data.message.ImageContent;
import dev.langchain4j.data.message.TextContent;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.model.output.FinishReason;
import dev.langchain4j.model.output.TokenUsage;
import dev.langchain4j.rag.content.Content;
import dev.langchain4j.service.Result;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;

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

    @Test
    void analyzeFoodPhoto_shouldPassContentsThrough() {
        UserMessage userMessage = UserMessage.from(
                TextContent.from("看看这顿饭多少热量"),
                ImageContent.from("aGVsbG8=", "image/png")
        );
        AiFitHelperService.FoodAnalysis expected = new AiFitHelperService.FoodAnalysis(
                List.of(new AiFitHelperService.FoodItem("鸡胸肉", 150.0, 200, 33.0, 0.0, 5.0, "medium")),
                200, 33.0, 0.0, 5.0, "份量靠拍照估算，误差 ±20%~30%，请确认");
        when(service.analyzeFoodPhoto("s1", userMessage.contents())).thenReturn(expected);

        AiFitHelperService.FoodAnalysis actual = newHelper().analyzeFoodPhoto("s1", userMessage);

        assertThat(actual).isSameAs(expected);
        assertThat(actual.totalKcal()).isEqualTo(200);
        assertThat(actual.items()).hasSize(1);
        verify(service).analyzeFoodPhoto("s1", userMessage.contents());
    }

    @Test
    void chatWithResult_shouldReturnResultWithMetadata() {
        Result<String> expected = Result.<String>builder()
                .content("高碳日碳水 3-5 g/kg")
                .tokenUsage(new TokenUsage(120, 30))
                .sources(List.of(Content.from("《减脂与碳水循环》")))
                .finishReason(FinishReason.STOP)
                .build();
        when(service.chatWithResult("s1", "高碳日吃多少碳水")).thenReturn(expected);

        Result<String> actual = newHelper().chatWithResult("s1", "高碳日吃多少碳水");

        assertThat(actual).isSameAs(expected);
        assertThat(actual.content()).isEqualTo("高碳日碳水 3-5 g/kg");
        assertThat(actual.tokenUsage().inputTokenCount()).isEqualTo(120);
        assertThat(actual.sources()).hasSize(1);
        assertThat(actual.finishReason()).isEqualTo(FinishReason.STOP);
        verify(service).chatWithResult("s1", "高碳日吃多少碳水");
    }
}
