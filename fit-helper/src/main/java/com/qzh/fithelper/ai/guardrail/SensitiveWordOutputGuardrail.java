package com.qzh.fithelper.ai.guardrail;

import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.guardrail.OutputGuardrail;
import dev.langchain4j.guardrail.OutputGuardrailResult;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * 输出护栏：模型回答里出现敏感词时拦下来（防止模型被诱导说出违规内容）。
 *
 * @author qizhenhai
 */
@Component
@RequiredArgsConstructor
public class SensitiveWordOutputGuardrail implements OutputGuardrail {

    public static final String REFUSAL_MESSAGE =
            "抱歉，这个话题我无法提供回答。如果你想聊健身、营养或训练相关的问题，我很乐意帮忙。";

    private final SensitiveWordStore sensitiveWordStore;

    @Override
    public OutputGuardrailResult validate(AiMessage responseFromLLM) {
        if (sensitiveWordStore.isEmpty() || responseFromLLM == null) {
            return success();
        }
        return sensitiveWordStore.containsSensitiveWord(responseFromLLM.text()) ? failure(REFUSAL_MESSAGE) : success();
    }
}
