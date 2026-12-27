package com.qzh.fithelper.ai;

import com.qzh.fithelper.ai.memory.AiChatMessageRepository;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 集成测试：SSE 流式输出（真实 DeepSeek + MySQL）。
 *
 * @author qizhenhai
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class AiStreamingTest {

    @LocalServerPort
    private int port;

    @Resource
    private AiFitHelperService aiFitHelperService;

    @Resource
    private AiChatMessageRepository repository;

    @Test
    void chatStreamShouldEmitPartialResponsesAndPersistMemory() throws Exception {
        String sessionId = UUID.randomUUID().toString();
        StringBuilder answer = new StringBuilder();
        AtomicInteger partialCount = new AtomicInteger();
        AtomicReference<Throwable> error = new AtomicReference<>();
        CountDownLatch done = new CountDownLatch(1);

        aiFitHelperService.chatStream(sessionId, "用一句话说说减脂的关键是什么")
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

        assertThat(done.await(90, TimeUnit.SECONDS)).as("流式输出应在 90 秒内完成").isTrue();
        assertThat(error.get()).isNull();
        assertThat(partialCount.get()).as("应该是分多次推送，而不是一次性返回").isGreaterThan(1);
        assertThat(answer.toString()).isNotBlank();

        System.out.println("\n========== chatStream ==========");
        System.out.println("partialCount = " + partialCount.get());
        System.out.println("answer = " + answer);
        System.out.println();

        // 流式调用同样写会话记忆：System + User + AI = 3 条
        assertThat(repository.findByMemoryIdOrderByIdAsc(sessionId)).hasSize(3);
    }

    @Test
    void controllerShouldReturnServerSentEvents() throws Exception {
        String url = "http://localhost:" + port + "/ai/chat?sessionId=" + UUID.randomUUID()
                + "&message=" + java.net.URLEncoder.encode("用一句话说说蛋白质的作用", java.nio.charset.StandardCharsets.UTF_8);

        HttpResponse<String> response = HttpClient.newHttpClient().send(
                HttpRequest.newBuilder(URI.create(url)).GET().build(),
                HttpResponse.BodyHandlers.ofString());

        System.out.println("\n========== SSE ==========");
        System.out.println("status = " + response.statusCode());
        System.out.println("content-type = " + response.headers().firstValue("Content-Type").orElse(""));
        System.out.println("body(前 400 字) = " + response.body().substring(0, Math.min(400, response.body().length())));
        System.out.println();

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.headers().firstValue("Content-Type").orElse("")).contains("text/event-stream");
        assertThat(response.body()).contains("data:");
    }

    @Test
    void postStreamEndpointShouldReturnSse() throws Exception {
        String body = "{\"sessionId\":\"" + UUID.randomUUID() + "\",\"message\":\"一句话说说碳水化合物对训练的作用\"}";
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/ai/chat/stream"))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();

        HttpResponse<String> response = HttpClient.newHttpClient()
                .send(request, HttpResponse.BodyHandlers.ofString());

        System.out.println("\n========== SSE (POST /ai/chat/stream) ==========");
        System.out.println("status = " + response.statusCode());
        System.out.println("content-type = " + response.headers().firstValue("Content-Type").orElse(""));
        System.out.println("body(前 300 字) = " + response.body().substring(0, Math.min(300, response.body().length())));
        System.out.println();

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.headers().firstValue("Content-Type").orElse("")).contains("text/event-stream");
        assertThat(response.body()).contains("data:");
    }
}
