package com.qzh.fithelper.ai.guardrail;

import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.ImageContent;
import dev.langchain4j.data.message.TextContent;
import dev.langchain4j.data.message.UserMessage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 纯单元测试：输入/输出敏感词护栏。
 *
 * @author qizhenhai
 */
class SensitiveWordGuardrailTest {

    @TempDir
    Path tempDir;

    private SensitiveWordInputGuardrail inputGuardrail;

    private SensitiveWordOutputGuardrail outputGuardrail;

    @BeforeEach
    void setUp() throws Exception {
        Path file = tempDir.resolve("sensitive-words.txt");
        Files.writeString(file, "测试禁词A\n", StandardCharsets.UTF_8);
        SensitiveWordStore store = new SensitiveWordStore(file.toString());
        inputGuardrail = new SensitiveWordInputGuardrail(store);
        outputGuardrail = new SensitiveWordOutputGuardrail(store);
    }

    @Test
    void inputGuardrail_shouldBlockSensitiveInput() {
        var result = inputGuardrail.validate(UserMessage.from("请你解释一下测试禁词A"));

        assertThat(result.isSuccess()).isFalse();
        // 失败文案是固定的，不能把命中的词漏给用户
        assertThat(result.toString()).contains(SensitiveWordInputGuardrail.REFUSAL_MESSAGE);
        assertThat(result.toString()).doesNotContain("测试禁词A");
    }

    @Test
    void inputGuardrail_shouldPassNormalInput() {
        var result = inputGuardrail.validate(UserMessage.from("我想减脂，高碳日吃多少碳水？"));

        assertThat(result.isSuccess()).isTrue();
    }

    @Test
    void inputGuardrail_shouldCheckTextOfMultimodalMessage() {
        UserMessage message = UserMessage.from(
                TextContent.from("测试禁词A"),
                ImageContent.from("https://example.com/a.png"));

        var result = inputGuardrail.validate(message);

        assertThat(result.isSuccess()).isFalse();
    }

    @Test
    void inputGuardrail_shouldPassMultimodalMessageWithoutSensitiveText() {
        UserMessage message = UserMessage.from(
                TextContent.from("帮我看看这顿饭的热量"),
                ImageContent.from("https://example.com/a.png"));

        assertThat(inputGuardrail.validate(message).isSuccess()).isTrue();
    }

    @Test
    void outputGuardrail_shouldBlockSensitiveOutput() {
        var result = outputGuardrail.validate(AiMessage.from("回答里包含了测试禁词A"));

        assertThat(result.isSuccess()).isFalse();
        assertThat(result.toString()).contains(SensitiveWordOutputGuardrail.REFUSAL_MESSAGE);
        assertThat(result.toString()).doesNotContain("测试禁词A");
    }

    @Test
    void outputGuardrail_shouldPassNormalOutput() {
        var result = outputGuardrail.validate(AiMessage.from("建议每天蛋白质摄入 1.6–2.2 g/kg 体重。"));

        assertThat(result.isSuccess()).isTrue();
    }

    @Test
    void guardrails_shouldPassEverythingWhenWordListEmpty() {
        SensitiveWordStore emptyStore = new SensitiveWordStore(tempDir.resolve("missing.txt").toString());
        var input = new SensitiveWordInputGuardrail(emptyStore);
        var output = new SensitiveWordOutputGuardrail(emptyStore);

        assertThat(input.validate(UserMessage.from("任何内容")).isSuccess()).isTrue();
        assertThat(output.validate(AiMessage.from("任何内容")).isSuccess()).isTrue();
    }
}
