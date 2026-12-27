package com.qzh.fithelper.ai.guardrail;

import dev.langchain4j.data.message.TextContent;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.guardrail.InputGuardrail;
import dev.langchain4j.guardrail.InputGuardrailResult;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.stream.Collectors;

/**
 * 输入护栏：用户消息命中敏感词时直接拦截，不发给模型。
 * <p>
 * 只取文本内容做检查（多模态消息里的图片不受影响），
 * 失败信息是固定文案，不含具体命中词，避免泄露词库。
 *
 * @author qizhenhai
 */
@Component
@RequiredArgsConstructor
public class SensitiveWordInputGuardrail implements InputGuardrail {

    public static final String REFUSAL_MESSAGE =
            "抱歉，你的输入涉及我不适合讨论的话题，无法回应。如果想聊健身、营养或训练相关的问题，我很乐意帮忙。";

    private final SensitiveWordStore sensitiveWordStore;

    @Override
    public InputGuardrailResult validate(UserMessage userMessage) {
        if (sensitiveWordStore.isEmpty() || userMessage == null) {
            return success();
        }
        String text = userMessage.contents().stream()
                .filter(TextContent.class::isInstance)
                .map(content -> ((TextContent) content).text())
                .collect(Collectors.joining("\n"));

        return sensitiveWordStore.containsSensitiveWord(text) ? failure(REFUSAL_MESSAGE) : success();
    }
}
