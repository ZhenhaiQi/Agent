package com.qzh.fithelper.ai;

import dev.langchain4j.guardrail.GuardrailException;
import dev.langchain4j.service.TokenStream;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.io.UncheckedIOException;

/**
 * AI 对话接口。
 * <ul>
 *   <li>{@code GET  /ai/chat?sessionId=..&message=..}：SSE 流式（短消息/调试用）；</li>
 *   <li>{@code POST /ai/chat/stream}：SSE 流式，参数走 JSON body（正式前端用这个，不怕 URL 长度限制）；</li>
 *   <li>{@code POST /ai/chat/tools/stream}：带 MCP 工具的 SSE 流式（包装食品条码查询、PubMed 文献检索）；</li>
 *   <li>{@code POST /ai/chat}：普通一次性返回。</li>
 * </ul>
 * 敏感词护栏命中时：流式接口返回一个名为 {@code guardrail} 的事件（内容是拒绝文案）后结束，
 * 非流式接口则抛出 {@link GuardrailException}。
 *
 * @author qizhenhai
 */
@RestController
@RequestMapping("/ai")
@Slf4j
public class AiController {

    private static final long SSE_TIMEOUT_MILLIS = 120_000L;

    @Resource
    private AiFitHelper aiFitHelper;

    /**
     * SSE 流式对话（GET，参数在查询串里）。
     */
    @GetMapping(value = "/chat", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter chatStream(@RequestParam String sessionId, @RequestParam String message) {
        return toSse(aiFitHelper.chatStream(sessionId, message));
    }

    /**
     * SSE 流式对话（POST，JSON body）——正式前端推荐用这个，长消息不受 URL 长度限制。
     */
    @PostMapping(value = "/chat/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter chatStreamByPost(@RequestBody ChatRequest request) {
        return toSse(aiFitHelper.chatStream(request.sessionId(), request.message()));
    }

    /**
     * 带 MCP 工具（Open Food Facts 条码/包装食品营养、PubMed 文献）的 SSE 流式对话。
     */
    @PostMapping(value = "/chat/tools/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter chatStreamWithTools(@RequestBody ChatRequest request) {
        return toSse(aiFitHelper.chatStreamWithTools(request.sessionId(), request.message()));
    }

    /**
     * 非流式对话。
     */
    @PostMapping("/chat")
    public String chat(@RequestBody ChatRequest request) {
        return aiFitHelper.chat(request.sessionId(), request.message());
    }

    /**
     * 把 TokenStream 接到 SseEmitter 上：每个片段一个事件，结束即完成，出错按护栏/异常分别处理。
     */
    private SseEmitter toSse(TokenStream stream) {
        SseEmitter emitter = new SseEmitter(SSE_TIMEOUT_MILLIS);
        try {
            stream.onPartialResponse(token -> send(emitter, token))
                    .onCompleteResponse(response -> emitter.complete())
                    .onError(error -> fail(emitter, error))
                    .start();
        } catch (Exception e) {
            fail(emitter, e);
        }
        return emitter;
    }

    private static void send(SseEmitter emitter, String token) {
        try {
            emitter.send(SseEmitter.event().data(token));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private void fail(SseEmitter emitter, Throwable error) {
        GuardrailException guardrailException = findGuardrailException(error);
        if (guardrailException != null) {
            try {
                emitter.send(SseEmitter.event().name("guardrail").data(guardrailException.getMessage()));
            } catch (IOException e) {
                log.warn("SSE 发送护栏提示失败", e);
            }
            emitter.complete();
            return;
        }
        log.warn("SSE 输出失败", error);
        emitter.completeWithError(error);
    }

    private static GuardrailException findGuardrailException(Throwable error) {
        Throwable current = error;
        while (current != null) {
            if (current instanceof GuardrailException guardrailException) {
                return guardrailException;
            }
            current = current.getCause();
        }
        return null;
    }

    /**
     * 请求体。
     */
    public record ChatRequest(String sessionId, String message) {
    }
}
