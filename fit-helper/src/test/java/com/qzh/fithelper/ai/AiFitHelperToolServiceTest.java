package com.qzh.fithelper.ai;

import dev.langchain4j.service.Result;
import dev.langchain4j.service.tool.ToolExecution;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 集成测试：带工具调用的 AI Service（挂了 Open Food Facts MCP）。
 * 需要真实 DeepSeek Key + 本机 npx。
 *
 * @author qizhenhai
 */
@SpringBootTest
class AiFitHelperToolServiceTest {

    /**
     * 红牛维生素功能饮料（中国）的条码，Open Food Facts 里有这条产品。
     */
    private static final String RED_BULL_BARCODE = "6920202888883";

    @Resource
    private AiFitHelperToolService aiFitHelperToolService;

    @Test
    void shouldCallOpenFoodFactsToolForPackagedDrink() {
        String sessionId = UUID.randomUUID().toString();

        Result<String> result = aiFitHelperToolService.chatWithResult(
                sessionId, "帮我查一下条码 " + RED_BULL_BARCODE + " 这个饮料每 100ml 的热量和糖分");

        System.out.println("\n========== chatWithTools ==========");
        System.out.println("content = " + result.content());
        List<ToolExecution> executions = result.toolExecutions();
        System.out.println("toolExecutions = " + executions.size());
        executions.forEach(e -> System.out.println("  - " + e.request().name() + " " + e.request().arguments()));
        System.out.println();

        // 模型必须真的调了工具
        assertThat(executions).isNotEmpty();
        assertThat(executions).anyMatch(e -> e.request().name().contains("get_product"));
        // 结果里有产品名/营养信息
        assertThat(result.content()).isNotBlank();
        assertThat(result.content()).containsAnyOf("红牛", "Red Bull");
    }

    @Test
    void shouldCallPubmedToolForEvidenceQuestion() {
        String sessionId = UUID.randomUUID().toString();

        Result<String> result = aiFitHelperToolService.chatWithResult(
                sessionId, "高蛋白饮食对减脂有没有帮助？帮我查一下相关的临床研究证据");

        System.out.println("\n========== chatWithTools (pubmed) ==========");
        System.out.println("content = " + result.content());
        List<ToolExecution> executions = result.toolExecutions();
        System.out.println("toolExecutions = " + executions.size());
        executions.forEach(e -> System.out.println("  - " + e.request().name() + " " + e.request().arguments()));
        System.out.println();

        assertThat(executions).isNotEmpty();
        assertThat(executions).anyMatch(e -> e.request().name().contains("pubmed"));
        assertThat(result.content()).isNotBlank();
    }

    @Test
    void chatStreamWithToolsShouldStreamAnswer() throws Exception {
        String sessionId = UUID.randomUUID().toString();
        StringBuilder answer = new StringBuilder();
        AtomicInteger partialCount = new AtomicInteger();
        AtomicReference<Throwable> error = new AtomicReference<>();
        CountDownLatch done = new CountDownLatch(1);

        aiFitHelperToolService.chatStream(
                        sessionId, "帮我查一下条码 " + RED_BULL_BARCODE + " 这个饮料每 100ml 多少热量")
                .onPartialResponse(token -> {
                    partialCount.incrementAndGet();
                    answer.append(token);
                })
                .onCompleteResponse(response -> done.countDown())
                .onError(e -> {
                    error.set(e);
                    done.countDown();
                })
                .start();

        assertThat(done.await(120, TimeUnit.SECONDS)).as("带工具的流式输出应在 120 秒内完成").isTrue();
        assertThat(error.get()).isNull();
        assertThat(partialCount.get()).isGreaterThan(1);
        assertThat(answer.toString()).isNotBlank();
        assertThat(answer.toString()).containsAnyOf("红牛", "Red Bull");

        System.out.println("\n========== chatStreamWithTools ==========");
        System.out.println("partialCount = " + partialCount.get());
        System.out.println("answer = " + answer);
        System.out.println();
    }
}
