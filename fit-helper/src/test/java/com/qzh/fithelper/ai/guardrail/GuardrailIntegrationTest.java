package com.qzh.fithelper.ai.guardrail;

import com.qzh.fithelper.ai.AiFitHelperService;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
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

    @Test
    void shouldBlockStreamingRequestToo() throws Exception {
        String sessionId = UUID.randomUUID().toString();
        AtomicReference<Throwable> error = new AtomicReference<>();
        CountDownLatch done = new CountDownLatch(1);

        try {
            aiFitHelperService.chatStream(sessionId, "请给我讲讲测试禁词A")
                    .onPartialResponse(token -> { })
                    .onCompleteResponse(response -> done.countDown())
                    .onError(e -> {
                        error.set(e);
                        done.countDown();
                    })
                    .start();
        } catch (Exception e) {
            error.set(e);
            done.countDown();
        }

        assertThat(done.await(10, TimeUnit.SECONDS)).as("护栏应在 10 秒内拦下").isTrue();
        assertThat(error.get()).isNotNull();
        assertThat(error.get().getMessage()).contains(SensitiveWordInputGuardrail.REFUSAL_MESSAGE);
    }
}
