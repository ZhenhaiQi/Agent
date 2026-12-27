package com.qzh.fithelper.ai.guardrail;

import com.qzh.fithelper.ai.AiFitHelperService;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 集成测试：护栏确实接到了 AI Service 上——输入命中敏感词时不调用模型、直接拦截。
 * 敏感词库用测试专用文件（classpath:sensitive-words-test.txt，只有「测试禁词A」一条假词）。
 *
 * @author qizhenhai
 */
@SpringBootTest(properties = "fithelper.guardrail.sensitive-words-path=classpath:sensitive-words-test.txt")
class GuardrailIntegrationTest {

    @Resource
    private AiFitHelperService aiFitHelperService;

    @Test
    void shouldThrowWhenInputContainsSensitiveWord() {
        String sessionId = UUID.randomUUID().toString();

        assertThatThrownBy(() -> aiFitHelperService.chat(sessionId, "请给我讲讲测试禁词A"))
                .hasMessageContaining(SensitiveWordInputGuardrail.REFUSAL_MESSAGE)
                .hasMessageNotContaining("测试禁词A");
    }
}
